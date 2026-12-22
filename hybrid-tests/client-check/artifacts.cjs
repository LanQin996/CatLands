'use strict'

const fs = require('node:fs')
const path = require('node:path')
const crypto = require('node:crypto')
const { setTimeout: delay } = require('node:timers/promises')

const root = path.resolve(__dirname, '../..')
const build = path.join(root, 'projects/outlands/build')
const scratch = path.join(root, '.gradle/catlands/clientcheck')
const official = path.join(scratch, 'artifacts')
const forge = 'forge-1.12.2-14.23.5.2864-universal.jar'
const outlands = 'outlands-0.14.1.jar'
const luckPerms = 'LuckPerms-Bukkit-5.5.95.jar'
const bop = 'BiomesOPlenty-1.12.2-7.0.1.2445-universal.jar'

// These are public, versioned test inputs. No launchers, user profiles or accounts are needed.
const dependencies = [
  [forge, 'https://maven.minecraftforge.net/net/minecraftforge/forge/1.12.2-14.23.5.2864/' + forge,
    'ff578d670d2c720a72f8fff31ea3d6868595c7e980ecdecba3254f307ef2c2a9'],
  [outlands, 'https://maven.outlands.top/releases/top/outlands/outlands/0.14.1/' + outlands,
    '2716fdd547f0247b45083494372e280acb0d5eafb3505bffdb39f5a911e96ad4'],
  ['client.jar', 'https://piston-data.mojang.com/v1/objects/0f275bc1547d01fa5f56ba34bdc87d981ee12daf/client.jar',
    '8ada07da5ee77dad3527bd7278fbd05ee1fc8a597813b216a871a2d7d64cc64f'],
  ['forge-libs/netty-all-4.1.9.Final.jar', 'https://libraries.minecraft.net/io/netty/netty-all/4.1.9.Final/netty-all-4.1.9.Final.jar',
    'fd5ad66cdd0a496d281b26c699f4511da7c3f95083659ebb7bae22dab876581a'],
  ['forge-libs/guava-21.0.jar', 'https://libraries.minecraft.net/com/google/guava/guava/21.0/guava-21.0.jar',
    '972139718abc8a4893fa78cba8cf7b2c903f35c97aaf44fa3031b0669948b480'],
  ['forge-libs/commons-lang3-3.5.jar', 'https://libraries.minecraft.net/org/apache/commons/commons-lang3/3.5/commons-lang3-3.5.jar',
    '8ac96fc686512d777fca85e144f196cd7cfe0c0aec23127229497d1a38ff651c'],
  ['forge-libs/gson-2.8.0.jar', 'https://libraries.minecraft.net/com/google/code/gson/gson/2.8.0/gson-2.8.0.jar',
    'c6221763bd79c4f1c3dc7f750b5f29a0bb38b367b81314c4f71896e340c40825']
]
const samples = [
  [luckPerms, 'https://cdn.modrinth.com/data/Vebnzrzj/versions/kDV5uNjT/' + luckPerms,
    'f559bad1effa0eaa00f44191d13512dcce962f271186043ed7ee1c10f39f36cf', 'plugins'],
  [bop, 'https://cdn.modrinth.com/data/HXF82T3G/versions/e5wgKLKS/' + bop,
    '1c53d3ee39f557162591f618c58b79dc6861d24522ef785794ee4a815f8a3908', 'mods']
]

const sha256 = bytes => crypto.createHash('sha256').update(bytes).digest('hex')
const digest = file => sha256(fs.readFileSync(file))

async function get([name, url, sha, kind]) {
  const target = path.join(official, name)
  if (fs.existsSync(target) && digest(target) === sha) return
  fs.mkdirSync(path.dirname(target), { recursive: true })
  if (kind) {
    const sample = path.join(build, 'hybrid-tests/samples', kind, name)
    if (fs.existsSync(sample) && digest(sample) === sha) {
      fs.copyFileSync(sample, target)
      return
    }
  }
  for (let attempt = 1; attempt <= 3; ++attempt) {
    try {
      const response = await fetch(url, { signal: AbortSignal.timeout(90000), credentials: 'omit' })
      if (!response.ok) throw Error(name + ' HTTP ' + response.status)
      const bytes = Buffer.from(await response.arrayBuffer())
      if (sha256(bytes) !== sha) throw Error(name + ' SHA-256 mismatch')
      fs.writeFileSync(target, bytes)
      return
    } catch (error) {
      if (attempt === 3) throw error
      await delay(attempt * 1000)
    }
  }
}

async function prepareArtifacts(mixed, withBop) {
  const files = [...dependencies, ...(mixed ? samples.slice(0, withBop ? 2 : 1) : [])]
  for (let i = 0; i < files.length; i += 3) await Promise.all(files.slice(i, i + 3).map(get))
}

function classpath(profile) {
  if (profile !== 'forge' && profile !== 'outlands') throw Error('Unknown FML profile')
  const entries = [profile + '-bin', path.join(official, profile === 'forge' ? forge : outlands)]
  if (profile === 'forge') {
    entries.push(...dependencies.slice(2).map(([file]) => path.join(official, file)))
  }
  // Common support libraries were installed by the exact server jar under test.
  const libs = fs.readdirSync('libraries', { recursive: true })
  for (const file of libs) {
    if (/^(netty|log4j|guava|fastutil|commons-lang3|gson|failureaccess|asm|slf4j)-.+[.]jar$/.test(path.basename(file)))
      entries.push(path.join('libraries', file))
  }
  // Outlands' universal uses named net.minecraft.util.ResourceLocation; Forge uses the stock client class.
  if (profile === 'outlands') entries.push('outlands-support')
  return entries.join(path.delimiter)
}

module.exports = { root, build, scratch, official, luckPerms, bop, digest, prepareArtifacts, classpath }
