'use strict'

// All game traffic is loopback-only and all writable state belongs to this run.
const fs = require('node:fs')
const path = require('node:path')
const { spawn, spawnSync } = require('node:child_process')
const { setTimeout: delay } = require('node:timers/promises')
const assert = require('node:assert/strict')
const {
  root,
  build,
  scratch,
  official,
  luckPerms,
  bop,
  digest,
  prepareArtifacts
} = require('./artifacts.cjs')
const metadata = fs.readFileSync(path.join(root, 'src/main/resources/META-INF/catlands.properties'), 'utf8')
const version = /^version=([a-zA-Z0-9.+-]+)$/m.exec(metadata)?.[1]
assert(version, 'Missing CatLands version')
const release = 'CatLands-1.12.2-' + version + '.jar'
const mode = process.argv[2] || 'mixed'
const overlay = process.argv.includes('--bop')
const mixed = mode === 'mixed' || mode === 'transfer'
assert(
  ['mixed', 'network', 'empty', 'transfer'].includes(mode) &&
    process.argv.slice(3).every((arg) => arg === '--bop') &&
    (!overlay || mixed),
  'Usage: node run.cjs [empty|network|transfer|mixed] [--bop]'
)
assert(Number(process.versions.node.split('.')[0]) >= 22, 'Node.js 22+ required')
require.resolve('minecraft-protocol')
const env = { ...process.env }
if (env.JAVA_HOME) env.PATH = path.join(env.JAVA_HOME, 'bin') + path.delimiter + env.PATH
for (const name of ['java', 'javac']) {
  const version = spawnSync(name, ['--version'], { env, encoding: 'utf8', windowsHide: true })
  assert(
    version.status === 0 && /\b25[. +]/.test(version.stdout.trim() + ' '),
    'Set JAVA_HOME to JDK 25: ' + name
  )
}
const src = path.join(build, 'libs', release)
const fixtures = path.join(build, 'hybrid-tests')
const eula = path.join(root, 'projects/outlands/run/eula.txt')
assert(
  fs.existsSync(eula) && /^eula=true\s*$/m.test(fs.readFileSync(eula, 'utf8')),
  'The owner must accept the Minecraft EULA in the development server directory first'
)
assert(
  fs.existsSync(src) &&
    fs.existsSync(path.join(build, 'classes/java/main/net/minecraft/util/ResourceLocation.class')),
  'Run :outlands:catlandsJar first'
)
const hash = digest(src)
const nick = 'CatLandsQA'
const stamp = new Date()
  .toISOString()
  .replace(/[^0-9]/g, '')
  .slice(0, 14)
fs.mkdirSync(path.join(scratch, 'runs'), { recursive: true })
const folder = fs.mkdtempSync(path.join(scratch, 'runs', stamp + '-' + hash.slice(0, 8) + '-' + mode + '-'))
const summary = {
  mode,
  overlay,
  hash,
  clients: [],
  permissions: [],
  dimensions: [],
  commands: [],
  artifacts: {},
  warnings: [],
  passed: false
}
const cachedLibraries = path.join(scratch, 'libraries')
function install(source, name) {
  const destination = path.join(folder, name)
  fs.mkdirSync(path.dirname(destination), { recursive: true })
  fs.copyFileSync(source, destination, fs.constants.COPYFILE_EXCL)
  summary.artifacts[name] = digest(destination)
}
function prepare() {
  console.log('Test folder:', folder, 'Jar:', hash)
  for (const sub of ['config', 'plugins/bStats', 'mods'])
    fs.mkdirSync(path.join(folder, sub), { recursive: true })
  install(src, release)
  assert.equal(summary.artifacts[release], hash)
  // Freeze the one named Minecraft value class used by RegistryData. A parallel IDE rebuild
  // must not change the client helper's classpath or let server FML shadow published codecs.
  const resource = 'net/minecraft/util/ResourceLocation.class'
  install(path.join(build, 'classes/java/main', resource), 'outlands-support/' + resource)
  // Copy the user's existing consent verbatim. Never generate or edit an acceptance file.
  install(eula, 'eula.txt')
  const settings = [
    'server-ip=127.0.0.1',
    'server-port=25644',
    'online-mode=false',
    'enable-rcon=false',
    'enable-query=false',
    'enable-command-block=false',
    'snooper-enabled=false',
    'level-name=world',
    'level-type=FLAT',
    'generate-structures=false',
    'spawn-protection=0',
    'spawn-monsters=false',
    'spawn-animals=false',
    'spawn-npcs=false',
    'view-distance=4',
    'max-players=2',
    'difficulty=0',
    'allow-flight=true',
    'motd=CatLands isolated local test'
  ]
  fs.writeFileSync(path.join(folder, 'server.properties'), settings.join('\n') + '\n')
  fs.writeFileSync(path.join(folder, 'config/forge.cfg'), 'general {\n    B:disableVersionCheck=true\n}\n')
  fs.writeFileSync(path.join(folder, 'catlands.yml'), 'disableUpdateGameProfile: true\n')
  fs.writeFileSync(path.join(folder, 'plugins/bStats/config.yml'), 'enabled: false\n')
  if (fs.existsSync(cachedLibraries))
    fs.cpSync(cachedLibraries, path.join(folder, 'libraries'), { recursive: true })
  if (mode !== 'empty')
    for (const name of ['CatLandsTestPlugin.jar', 'CatLandsNmsTest.jar'])
      install(path.join(fixtures, 'plugins', name), 'plugins/' + name)
  if (mixed) {
    install(path.join(fixtures, 'mods/CatLandsTestMod.jar'), 'mods/CatLandsTestMod.jar')
    install(path.join(official, luckPerms), 'plugins/' + luckPerms)
    if (overlay) install(path.join(official, bop), 'mods/' + bop)
  }
}
// Only start processes in the fresh test instance; nothing writes into the source checkout.
env.CATLANDS_CLIENT_CHECK = folder

function job(name, application, args, cwd = folder) {
  const command = spawn(application, args, { cwd, env, windowsHide: true, stdio: ['pipe', 'pipe', 'pipe'] })
  const file = fs.createWriteStream(path.join(folder, name + '.log'), { flags: 'wx' })
  let output = '',
    ended = false
  const done = new Promise((resolve) => {
    command.on('error', error => {
      output += error.message
      file.write(error.message)
    })
    command.on('close', (code) => {
      ended = true
      file.end(() => resolve(code))
    })
  })
  for (const stream of [command.stdout, command.stderr]) {
    stream.setEncoding('utf8')
    stream.on('data', (chunk) => {
      output += chunk
      file.write(chunk)
    })
  }
  command.stdin.on('error', (e) => {
    if (!ended) console.error(name, 'stdin', e.message)
  })
  async function expect(pattern, cursor = 0, ms = 11000) {
    const until = Date.now() + ms
    while (Date.now() < until) {
      const part = output.slice(cursor)
      if (typeof pattern === 'string' ? part.includes(pattern) : pattern.test(part)) return part
      if (ended) break
      await delay(75)
    }
    throw Error(name + ' missing ' + pattern + '; recent output: ' + output.slice(-540))
  }
  const send = (line) => {
    assert(!ended, name + ' already ended')
    const cursor = output.length
    summary.commands.push([name, line])
    console.log(name, '>', line)
    command.stdin.write(line + '\n')
    return cursor
  }
  const close = async (line, ms = 40000) => {
    if (!ended) send(line)
    const until = Date.now() + ms
    while (!ended && Date.now() < until) await delay(100)
    assert(ended, name + ' did not exit after ' + line)
    const code = await done
    assert.equal(code, 0, name + ' exit status; recent output: ' + output.slice(-500))
  }
  return {
    get text() {
      return output
    },
    get ended() {
      return ended
    },
    expect,
    send,
    close,
    done
  }
}
let server, client
const initial = '0.5 4 0.5 0 30'
async function start(name) {
  assert(!server || server.ended)
  server = job(
    name,
    'java',
    ['-Xms384M', '-Xmx1400M', '-Djava.awt.headless=true', '-jar', release, 'nogui'],
    folder
  )
  await server.expect('Starting Minecraft server on 127.0.0.1:25644', 0, 600000)
  await server.expect('Done (', 0, 180000)
  if (mode !== 'empty') await server.expect('CLTEST PASS plugin.inventory')
  if (mixed) {
    await server.expect('CLTEST PASS hybrid.world.72')
    await server.expect('[LuckPerms] Successfully enabled')
  }
}
async function connect(profile, stage) {
  assert(!client || client.ended)
  const pos = server.text.length
  const args = [path.join(__dirname, 'client.cjs'), profile, '--manual']
  if (mixed) args.push('--testmod')
  if (overlay) args.push('--bop')
  client = job(stage, process.execPath, args)
  if (profile !== 'vanilla') await client.expect(/FML "COMPLETE \d+ \d+"/, 0, 25000)
  await client.expect('play.login', 0, 25000)
  await client.expect('CatLands client QA', 0, 13000)
  assert(client.text.includes('CatLands ' + version + ' | Minecraft 1.12.2'), 'missing /catlands version response')
  await server.expect('logged in with entity', pos)
  if (mode !== 'empty') await server.expect('CLTEST PASS player.join', pos)
  if (profile !== 'vanilla') await server.expect('Server side modded connection established', pos)
  else await server.expect('Server side vanilla connection established', pos)
  assert.equal(
    (server.text.slice(pos).match(/CLTEST PASS player[.]join/g) || []).length,
    mode === 'empty' ? 0 : 1
  )
  console.log('CONNECTED', profile)
}
async function disconnect(name) {
  const pos = server.text.length
  await client.close('quit')
  await server.expect(nick + ' left the game', pos)
  summary.clients.push([name, JSON.parse(client.text.match(/ results (\{.*\})/)[1])])
}
async function shutdown() {
  await server.close('stop')
  assert(server.text.includes('Saving chunks for level'))
  assert(!server.text.includes('CLTEST FAIL'), 'fixture reported failure')
  summary.warnings.push(
    ...server.text.split(/\r?\n/).filter((v) => /moved too quickly|ERROR|Exception|\bFATAL\b/.test(v))
  )
}
async function lp(node, value) {
  const action = value == null ? 'unset' : 'set'
  const command =
    'lp user ' +
    nick +
    ' permission ' +
    action +
    ' catlandstest.' +
    node +
    (value == null ? '' : ' ' + value)
  const mark = server.send(command)
  // LuckPerms can briefly emit the untranslated success key while refreshing its translations.
  const ack = /\[LP\] ([^\r\n]+)\r?\n/
  const reply = (await server.expect(ack, mark)).match(ack)[1]
  const expected = value == null ? 'Unset catlandstest.' + node : 'Set catlandstest.' + node + ' to ' + value
  assert(
    reply.startsWith(expected + ' for ' + nick.toLowerCase() + ' ') ||
      reply === 'luckperms.command.generic.permission.' + action + '.',
    'Unexpected LuckPerms reply: ' + reply
  )
  await delay(320)
}
async function playerPass(line, id) {
  const pos = server.text.length
  client.send(line)
  await server.expect('CLTEST PASS player.' + id, pos)
}
async function checkPermission(value) {
  await lp('use', value)
  const action = value ? 'allow' : 'deny'
  const mark = client.text.length
  await playerPass('/clperm ' + action, 'permission.' + action)
  // The client log contains a JSON-encoded Minecraft chat component string.
  const chat = / chat (".*catlandstest[.]use.*")\r?\n/
  const component = JSON.parse(JSON.parse((await client.expect(chat, mark)).match(chat)[1]))
  const message = [component.text, ...(component.extra || []).map((part) => part.text)].join('')
  assert.equal(message, 'catlandstest.use: Forge=' + value + ', Bukkit=' + value)
  summary.permissions.push({ action, message })
}
async function teleport(y) {
  const mark = client.text.length
  server.send('minecraft:tp ' + nick + ' ' + (y === 4 ? initial : '0.5 ' + y + ' 0.5 0 0'))
  await client.expect('position {"x":0.5,"y":' + y + ',"z":0.5', mark)
  await delay(360)
}
async function exercise() {
  await lp('control', true)
  await lp('item', true)
  await checkPermission(true)
  await checkPermission(false)
  await teleport(4)
  const base = client.text.length
  server.send('minecraft:setblock 0 4 2 minecraft:stone')
  server.send('minecraft:give ' + nick + ' minecraft:diamond_pickaxe 1')
  server.send('minecraft:give ' + nick + ' minecraft:stone 3')
  await client.expect('slot [0,37,[1,3,0,', base)
  for (const [action, packet, selected] of [
    ['break', 'dig', 0],
    ['place', 'place', 1],
    ['damage', 'fall', 1]
  ]) {
    client.send('hold ' + selected)
    await delay(150)
    const mark = client.send('/cltest cancel ' + action)
    await client.expect('will cancel your next ' + action, mark)
    if (action === 'damage') await teleport(12)
    await playerPass(packet, action)
    await delay(220)
    if (action === 'break') await client.expect('"z":2},"type":16', mark)
    if (action === 'place') {
      await client.expect('"y":5,"z":2},"type":0', mark)
      await client.expect('[37,[1,3,0,', mark)
    }
  }
}
async function dimensions() {
  for (const [dim, y] of [
    [-1, 129],
    [1, 90],
    [72, 4],
    [0, 4]
  ]) {
    const pos = client.text.length
    const mark = server.send('forge setdim ' + nick + ' ' + dim + ' 0 ' + y + ' 0')
    await client.expect('respawn {"dimension":' + dim + ',', pos, 26000)
    await client.expect('position {"x":0.5,"y":' + y + ',"z":0.5', pos)
    const received = await server.expect('CLTEST PASS player.world.', mark)
    const world = Number(received.match(/CLTEST PASS player[.]world[.](-?\d+)/)[1])
    await delay(300)
    const check = server.send('minecraft:testfor ' + nick + ' {Dimension:' + dim + '}')
    const reply = await server.expect(/Found CatLandsQA|did not match/, check)
    const nbt = reply.includes('Found ' + nick)
    summary.dimensions.push({ client: dim, bukkit: world, nbt })
    assert.equal(world, dim, 'Bukkit world disagrees with respawn')
    assert(nbt, 'player NBT dimension disagrees with respawn')
    assert.equal(
      (server.text.slice(mark).match(/CLTEST PASS player[.]world[.]/g) || []).length,
      1,
      'duplicate event'
    )
  }
}
async function storeItem() {
  const since = client.text.length
  await playerPass('/clnms issue', 'issued')
  const slot = await client.expect(/slot \[0,38,\[\d+,2,7,.*CatLandsSession/, since)
  const id = Number(slot.match(/slot \[0,38,\[(\d+),2,7,/)[1])
  summary.itemId = id
  const mark = client.send('move 38 9')
  await client.expect('moved [[9,[' + id + ',2,7,', mark)
  assert.equal((client.text.slice(mark).match(/"accepted":true/g) || []).length, 2)
  await lp('use', null)
  await lp('control', null)
}
async function replay() {
  await prepareArtifacts(mixed, overlay)
  prepare()
  await start('before-server')
  const compiler = job('codec-preflight', process.execPath, [path.join(__dirname, 'fml.cjs')])
  assert.equal(await compiler.done, 0, 'unable to compile official client codecs; see codec-preflight.log')
  if (mode === 'empty' || mode === 'network') {
    for (const profile of ['vanilla', 'forge', 'outlands']) {
      await connect(profile, profile + '-client')
      await disconnect(profile)
      await delay(4500)
    }
  } else {
    await connect('outlands', 'before-client')
    if (mode === 'mixed') await exercise()
    await dimensions()
    if (mode === 'mixed') await storeItem()
    await disconnect('outlands')
  }
  await shutdown()
  if (mode === 'mixed') {
    await start('after-server')
    await connect('forge', 'after-client')
    assert(
      client.text.includes('inventory [[9,[' + summary.itemId + ',2,7,'),
      'previous item missing from server inventory'
    )
    await playerPass('/clnms verify', 'restored')
    await lp('item', null)
    await disconnect('forge')
    await shutdown()
  }
  assert.equal(summary.warnings.length, 0, 'server logged errors, exceptions or movement warnings')
  if (!fs.existsSync(cachedLibraries)) {
    fs.cpSync(path.join(folder, 'libraries'), cachedLibraries, { recursive: true })
  }
  summary.passed = true
}
replay()
  .catch((error) => {
    summary.failure = error.message
    process.exitCode = 1
    console.error(error.message)
  })
  .finally(async () => {
    if (client && !client.ended) await client.close('quit').catch(console.error)
    if (server && !server.ended) await server.close('stop').catch(console.error)
    fs.writeFileSync(path.join(folder, 'report.json'), JSON.stringify(summary, null, 2) + '\n')
    console.log('PASS', summary.passed, 'WARNINGS', summary.warnings.length, path.join(folder, 'report.json'))
  })
