'use strict'

if (process.env.CATLANDS_CLIENT_CHECK !== process.cwd()) {
  throw new Error('This test client must be started by run.cjs in its disposable server instance')
}
const mc = require('minecraft-protocol')
const nickname = 'CatLandsQA'
const options = {
  host: '127.0.0.1',
  port: 25644,
  version: '1.12.2',
  username: nickname,
  auth: 'offline',
  keepAlive: true,
  hideErrors: true,
  checkTimeoutInterval: 30000
}
const log = (label, value) => console.log(new Date().toISOString(), label, JSON.stringify(value))
const profile = process.argv[2] || 'vanilla'
if (!['vanilla', 'forge', 'outlands'].includes(profile)) throw new Error('Unsupported test name')
if (profile !== 'vanilla') options.fakeHost = '127.0.0.1\0FML\0'
const client = mc.createClient(options)
const finishedFml =
  profile === 'vanilla'
    ? () => true
    : require('./fml.cjs')(client, profile, log, process.argv.includes('--testmod'))
const seen = { login: 0, position: 0, chunks: 0, chat: 0, dimensions: [] }
let started = false
let done = false
const confirm = () => {
  if (done) return
  done = true
  log('results', seen)
  process.exitCode = seen.login && seen.position && seen.chunks && finishedFml() ? 0 : 1
  client.end('QA complete')
}
const manual = process.argv.includes('--manual')
const timeout = setTimeout(confirm, manual ? 900000 : 30000)
if (manual) require('./interactions.cjs')(client, log, confirm)
client.on('login', (packet) => {
  seen.login++
  seen.dimensions.push(packet.dimension)
  log('play.login', packet)
  client.write('settings', {
    locale: 'en_US',
    viewDistance: 4,
    chatFlags: 0,
    chatColors: true,
    skinParts: 127,
    mainHand: 1
  })
})
client.on('position', (p) => {
  seen.position++
  log('position', p)
  client.write('teleport_confirm', { teleportId: p.teleportId })
  client.write('position_look', { x: p.x, y: p.y, z: p.z, yaw: p.yaw, pitch: p.pitch, onGround: true })
  if (!started) {
    started = true
    setTimeout(() => client.write('chat', { message: '/catlands version' }), 950)
    setTimeout(() => client.write('chat', { message: 'CatLands client QA' }), 1700)
    if (!manual) setTimeout(confirm, 4100)
  }
})
client.on('map_chunk', () => {
  seen.chunks++
})
client.on('chat', (p) => {
  seen.chat++
  log('chat', p.message)
})
client.on('respawn', (p) => {
  seen.dimensions.push(p.dimension)
  log('respawn', p)
})
client.on('custom_payload', (p) => log('channel', [p.channel, p.data.length]))
for (const event of ['kick_disconnect', 'disconnect', 'error'])
  client.on(event, (p) => log(event, p.message || p.reason || p))
client.on('end', (reason) => {
  clearTimeout(timeout)
  if (!done) process.exitCode = 1
  log('end', reason)
})
