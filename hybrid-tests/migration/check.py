"""Exercise a legacy Forge world migration with a standalone CatLands distribution."""
import argparse
import gzip
import hashlib
import io
from pathlib import Path
import shutil
import socket
import struct
import subprocess
import tempfile
import time
import zipfile


SEED = -7766554433221100
HOST, PORT = '127.0.0.1', 25659
WORLDS = {0: '', -1: 'DIM-1', 1: 'DIM1'}
ROOT = bytes((10, 0, 0))  # unnamed TAG_Compound


def require(condition, message):
    if not condition:
        raise ValueError(message)


# Compounds are dicts. Keep every other payload opaque, including modified UTF-8
# and list elements: only the three numeric fields under test need changing.
def encode(compound):
    result = bytearray()
    for key, value in compound.items():
        kind, payload = (10, encode(value)) if isinstance(value, dict) else value
        result.extend(struct.pack('>BH', kind, len(key)) + key + payload)
    return bytes(result) + bytes(1)


def load(path):
    with gzip.open(path, 'rb') as f:
        raw = f.read((16 << 20) + 1)
    require(len(raw) <= 16 << 20, 'Expected a small empty QA level.dat')
    stream = io.BytesIO(raw)

    def take(n):
        require(0 <= n <= len(raw) - stream.tell(), 'Invalid NBT length')
        return stream.read(n)

    def string():
        return take(int.from_bytes(take(2), 'big'))

    def read(kind):
        start = stream.tell()
        if kind == 10:
            children = {}
            while (child := take(1)[0]):
                name = string()
                require(name not in children, 'Duplicate NBT key')
                children[name] = read(child)
            return children
        if 1 <= kind <= 6:
            take((1, 2, 4, 8, 4, 8)[kind - 1])
        elif kind == 8:
            string()
        elif kind == 9:
            child = take(1)[0]
            for _ in range(int.from_bytes(take(4), 'big')):
                read(child)
        elif kind in (7, 11, 12):
            take(int.from_bytes(take(4), 'big') * {7: 1, 11: 4, 12: 8}[kind])
        else:
            raise ValueError(f'Invalid NBT type: {kind}')
        return kind, raw[start:stream.tell()]

    require(take(3) == ROOT, 'Expected an unnamed NBT compound')
    root = read(10)
    require(ROOT + encode(root) == raw, 'NBT round trip was not lossless')
    return root


def prepare(source, world, player):
    def ignore(folder, names):
        skipped = []
        for name in names:
            entry = Path(folder) / name
            require(not entry.is_symlink() and not entry.is_junction(), 'Links not allowed in QA world')
            if name == 'session.lock' or (name.startswith('level.dat') and entry != source / 'level.dat'):
                skipped.append(name)
        return skipped

    require(not source.is_symlink() and not source.is_junction(), 'Expected a direct QA world path')
    source = source.resolve(strict=True)
    require(not world.is_relative_to(source), 'Temporary directory inside QA world')
    require(not (source / 'server.properties').exists(), 'Do not supply a server directory')
    require(all((source / d).is_dir() for d in ('DIM-1', 'DIM1', 'region')), 'Expected a QA world directory')
    players = source / 'playerdata'
    require(not players.is_symlink() and not players.is_junction() and not any(players.glob('*')),
            'Expected a world without player files')
    shutil.copytree(source, world, ignore=ignore)
    path = world / 'level.dat'
    root = load(path)
    data = root[b'Data']
    require(b'Player' not in data, 'Expected an unplayed QA world')
    require(root[b'FML'][b'Registries'] and len(root[b'FML'][b'ModList'][1]) > 5 and
            root[b'forge'] and data[b'ForgeDataVersion'], 'Missing Forge metadata in QA input')
    data[b'dimension'] = (3, struct.pack('>i', 0))
    data[b'RandomSeed'] = (4, struct.pack('>q', SEED))
    data[b'Player'] = {b'Dimension': (3, struct.pack('>i', player))}
    path.write_bytes(gzip.compress(ROOT + encode(root), mtime=0))
    require(load(path) == root, 'Synthetic level.dat did not round trip')
    for dim in ('DIM-1', 'DIM1'):
        require(not any((world / dim).glob('level.dat*')), f'Unexpected {dim} metadata')
    return root


def verify(world, expected):
    errors = []
    for dim, folder in WORLDS.items():
        root = load(world / folder / 'level.dat')
        data = root[b'Data']
        for key, kind, value in ((b'dimension', 3, dim), (b'RandomSeed', 4, SEED)):
            tag, raw = data.get(key, (0, b''))
            actual = int.from_bytes(raw, 'big', signed=True) if tag == kind else None
            if actual != value:
                errors.append(f'DIM{dim} {key.decode()}={actual}, expected {value}')
        if dim == 0:
            for key in (b'FML', b'forge'):
                if root.get(key) != expected[key]:
                    errors.append(f'Missing or changed {key.decode()}')
            for key in (b'Player', b'ForgeDataVersion'):
                if data.get(key) != expected[b'Data'][key]:
                    errors.append(f'Missing or changed Data.{key.decode()}')
    require(not errors, '; '.join(errors))


def launch(java, work):
    with socket.socket() as sock:
        if hasattr(socket, 'SO_EXCLUSIVEADDRUSE'):
            sock.setsockopt(socket.SOL_SOCKET, socket.SO_EXCLUSIVEADDRUSE, 1)
        sock.bind((HOST, PORT))  # never connect to or stop an existing server
    (work / 'server.properties').write_text(
        f'server-ip={HOST}\nserver-port={PORT}\nlevel-name=world-empty\nlevel-seed=424242\n'
        'online-mode=true\nwhite-list=true\nenable-query=false\nenable-rcon=false\n'
        'view-distance=4\nsnooper-enabled=false\nallow-nether=true\n', encoding='ascii')
    cmd = [java, '-Xmx1228M', '-Djava.awt.headless=true', '-jar', 'CatLands.jar', 'nogui']
    log = work / 'console.log'
    with log.open('wb') as out, subprocess.Popen(cmd, cwd=work, stdin=subprocess.PIPE,
                                                stdout=out, stderr=subprocess.STDOUT) as proc:
        try:
            deadline = time.monotonic() + 600
            while proc.poll() is None and b'Done (' not in log.read_bytes():
                if time.monotonic() >= deadline:
                    raise TimeoutError('Startup exceeded 600 seconds')
                time.sleep(0.25)
            if proc.poll() is None:
                proc.communicate(b'save-all\nstop\n', timeout=60)
        finally:
            if proc.poll() is None:
                proc.kill()
                proc.wait()
    text = log.read_text(encoding='utf-8', errors='replace')
    markers = [f'Starting Minecraft server on {HOST}:{PORT}', 'Done (', 'Saved the world',
               'Stopping server', 'Saving worlds']
    markers.extend(f'Loading dimension {dim} (' for dim in WORLDS)
    missing = [marker for marker in markers if marker not in text]
    require(proc.returncode == 0 and not missing, f'Server exit {proc.returncode}, missing {missing}')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--jar', type=Path, required=True)
    parser.add_argument('--qa-world', type=Path, required=True, help='Unplayed, disposable QA world folder')
    parser.add_argument('--eula', type=Path, required=True, help='Previously accepted test eula.txt')
    parser.add_argument('--java', default='java', help='Java 25 executable')
    parser.add_argument('--player-dimension', type=int, choices=(-1, 72), default=-1)
    args = parser.parse_args()
    java = shutil.which(args.java)
    require(java, 'Java not found')
    eula = args.eula.read_bytes()
    settings = [s.strip() for s in eula.splitlines() if s.strip() and not s.lstrip().startswith((b'#', b'!'))]
    require(settings == [b'eula=true'], 'Provide a test EULA file you have already accepted')
    with tempfile.TemporaryDirectory(prefix='CatLands migration ') as temp:
        work = Path(temp).resolve()
        jar = work / 'CatLands.jar'
        shutil.copyfile(args.jar, jar)
        with zipfile.ZipFile(jar) as archive:
            require('catlands/libraries.tsv' in archive.namelist(), 'Expected a CatLands distribution')
        (work / 'eula.txt').write_bytes(eula)
        world = work / 'world-empty'
        expected = prepare(args.qa_world, world, args.player_dimension)
        digest = hashlib.sha256(jar.read_bytes()).hexdigest()
        print(f'JAR sha256={digest} Player.Dimension={args.player_dimension}', flush=True)
        try:
            launch(Path(java).resolve(), work)
            verify(world, expected)
        except Exception:
            if (work / 'console.log').exists():
                print((work / 'console.log').read_text(encoding='utf-8', errors='replace')[-1500:])
            raise
    print(f'PASS: dimensions 0/-1/1, seed {SEED}, player and Forge metadata preserved')


if __name__ == '__main__':
    try:
        main()
    except (ValueError, OSError, KeyError, zipfile.BadZipFile, subprocess.TimeoutExpired) as exc:
        raise SystemExit(f'FAIL: {exc}') from exc
