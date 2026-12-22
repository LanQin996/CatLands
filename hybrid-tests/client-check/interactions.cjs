'use strict'
// Only local QA commands for the disposable CatLands 1.12.2 fixture.
module.exports = function interactions(client, log, confirm) {
  const input = require('node:readline').createInterface({ input: process.stdin })
  const inventory = new Map()
  const pos = { x: 0, y: 0, z: 0, yaw: 0, pitch: 0 }
  let number = 1
  let selected = 0
  let cursor = { blockId: -1 }
  const pending = new Map()
  const sleep = (ms) => new Promise((done) => setTimeout(done, ms))
  const short = (item) =>
    item?.blockId >= 0
      ? [item.blockId, item.itemCount, item.itemDamage, Object.keys(item.nbtData?.value || {})]
      : null
  const items = () =>
    Array.from(inventory)
      .filter(([i, v]) => v?.blockId >= 0)
      .map(([i, v]) => [i, short(v)])
  function slot(i, item) {
    inventory.set(i, item)
  }
  client.on('end', () => {
    input.close()
    process.stdin.pause()
  })
  client.on('window_items', (p) => {
    if (p.windowId === 0) {
      p.items.forEach((v, i) => slot(i, v))
      log('inventory', items())
    }
  })
  client.on('set_slot', (p) => {
    if (p.windowId === 0) slot(p.slot, p.item)
    else if (p.slot === -1) cursor = p.item
    log('slot', [p.windowId, p.slot, short(p.item)])
  })
  client.on('position', (p) => Object.assign(pos, p))
  client.on('held_item_slot', (p) => {
    selected = p.slot
    log('server.held', selected)
  })
  client.on('update_health', (p) => log('health', p))
  client.on('transaction', (p) => {
    log('transaction', p)
    if (!p.accepted) client.write('transaction', { windowId: p.windowId, action: p.action, accepted: true })
    const op = pending.get(p.action)
    if (op) {
      pending.delete(p.action)
      op(p.accepted)
    }
  })
  client.on('block_change', (p) => {
    if (Math.abs(p.location.x) < 5 && Math.abs(p.location.z) < 5) log('block', p)
  })
  function click(i) {
    return new Promise((resolve, reject) => {
      const action = number++
      const item = inventory.get(i) || { blockId: -1 }
      const before = cursor
      const timeout = setTimeout(() => {
        pending.delete(action)
        reject(Error('No click confirmation'))
      }, 3000)
      pending.set(action, (ok) => {
        clearTimeout(timeout)
        if (!ok) return reject(Error('Click rejected'))
        slot(i, before)
        cursor = item
        resolve()
      })
      client.write('window_click', { windowId: 0, slot: i, mouseButton: 0, action, mode: 0, item })
    })
  }
  const target = { x: 0, y: 4, z: 2 }
  async function run(line) {
    const [name, a, b] = line.split(' ')
    log('action', line)
    if (line.startsWith('/') && ['/cltest', '/clperm', '/clnms', '/catlands'].includes(name))
      client.write('chat', { message: line })
    else if (name === 'inventory') log('inventory', items())
    else if (name === 'hold') {
      selected = Number(a)
      if (!Number.isInteger(selected) || selected < 0 || selected > 8) throw Error('hotbar')
      client.write('held_item_slot', { slotId: selected })
      log('holding', short(inventory.get(36 + selected)))
    } else if (name === 'dig') {
      client.write('block_dig', { status: 0, location: target, face: 2 })
      for (let i = 0; i < 12; i++) {
        client.write('arm_animation', { hand: 0 })
        await sleep(90)
      }
      client.write('block_dig', { status: 2, location: target, face: 2 })
    } else if (name === 'place') {
      client.write('block_place', {
        location: target,
        direction: 1,
        hand: 0,
        cursorX: 0.5,
        cursorY: 1,
        cursorZ: 0.5
      })
      client.write('arm_animation', { hand: 0 })
    } else if (name === 'fall') {
      if (pos.y <= 4 || pos.y > 16 || Math.abs(pos.x) > 1 || Math.abs(pos.z) > 1)
        throw Error('not over the prepared flat test area')
      let vy = 0
      while (pos.y > 4) {
        vy = (vy - 0.08) * 0.98
        pos.y = Math.max(4, pos.y + vy)
        client.write('position', { x: pos.x, y: pos.y, z: pos.z, onGround: pos.y === 4 })
        await sleep(50)
      }
    } else if (name === 'move') {
      const from = Number(a),
        to = Number(b)
      if (!inventory.get(from) || inventory.get(from).blockId < 0 || inventory.get(to)?.blockId >= 0)
        throw Error('invalid source/destination')
      await click(from)
      await sleep(180)
      await click(to)
      log('moved', items())
    } else if (name === 'quit') confirm()
    else throw Error('unknown action')
  }
  let chain = Promise.resolve()
  input.on('line', (line) => {
    chain = chain.then(() => run(line.trim())).catch((err) => log('test.error', err.message))
  })
}
