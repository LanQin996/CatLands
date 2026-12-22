'use strict'

const path = require('node:path')
const { spawn, spawnSync } = require('node:child_process')
const readline = require('node:readline')
const { classpath } = require('./artifacts.cjs')

if (require.main === module) {
  // The two real loaders have different binary signatures (e.g. ResourceLocation vs nf).
  for (const profile of ['forge', 'outlands']) {
    const result = spawnSync('javac', [
      '-encoding', 'UTF-8', '-proc:none', '-cp', classpath(profile),
      '-d', profile + '-bin', path.join(__dirname, 'FmlCodec.java')
    ], { windowsHide: true, stdio: 'inherit' })
    if (result.error) throw result.error
    if (result.status !== 0) process.exit(result.status || 1)
  }
}

module.exports = function attach(client, profile, log, testMod) {
  const args = ['-Djava.awt.headless=true', '-Xmx128M',
    '-Dlog4j2.configurationFile=' + path.join(__dirname, 'codec-log4j2.xml'),
    '-cp', classpath(profile), 'qa.codec.FmlCodec', profile]
  if (testMod) args.push('testmod')
  if (process.argv.includes('--bop')) args.push('bop')
  const child = spawn('java', args, { windowsHide: true })
  child.stdin.on('error', error => log('codec.pipe', error.message))
  child.stderr.on('data', data => log('codec.stderr', data.toString()))
  let complete = false
  readline.createInterface({ input: child.stdout }).on('line', line => {
    if (line.startsWith('SEND ')) {
      client.write('custom_payload', { channel: 'FML|HS', data: Buffer.from(line.slice(5), 'base64') })
    } else {
      log('FML', line)
      if (line.startsWith('COMPLETE ')) complete = true
    }
  })
  child.on('error', error => { log('codec.failed', error.message); client.end('codec failed') })
  child.on('exit', code => {
    if (code !== 0) {
      complete = false
      log('codec.failed', code)
      client.end('codec failed')
    }
  })
  client.on('custom_payload', packet => {
    if (packet.channel !== 'FML|HS' || child.stdin.destroyed) return
    if (packet.data[0] === 0) {
      client.write('custom_payload', { channel: 'REGISTER', data: Buffer.from('FML|HS\0FML\0FML|MP\0FORGE') })
    }
    child.stdin.write(packet.data.toString('base64') + '\n')
  })
  client.on('end', () => child.stdin.end())
  return () => complete
}
