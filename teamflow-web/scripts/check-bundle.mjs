/* global process, console */
import { readdirSync, statSync } from 'node:fs'
import { join } from 'node:path'

const assetDir = join(process.cwd(), 'dist', 'assets')
const assets = readdirSync(assetDir)
  .filter((name) => name.endsWith('.js'))
  .map((name) => ({ name, size: statSync(join(assetDir, name)).size }))
  .sort((left, right) => right.size - left.size)

const budgets = {
  entry: 150 * 1024,
  nonVendor: 150 * 1024,
  elementPlus: 1000 * 1024,
}

const entry = assets.find((asset) => /^index-.*\.js$/.test(asset.name))
const elementPlus = assets.find((asset) => /^element-plus-.*\.js$/.test(asset.name))
const failures = []

if (!entry) {
  failures.push('缺少入口 chunk（index-*.js）')
} else if (entry.size > budgets.entry) {
  failures.push(`入口 chunk ${entry.name} 为 ${entry.size} 字节，超过预算 ${budgets.entry}`)
}

if (!elementPlus) {
  failures.push('缺少 element-plus vendor chunk')
} else if (elementPlus.size > budgets.elementPlus) {
  failures.push(`element-plus chunk ${elementPlus.name} 为 ${elementPlus.size} 字节，超过预算 ${budgets.elementPlus}`)
}

for (const asset of assets) {
  if (asset === elementPlus || asset.size <= budgets.nonVendor) {
    continue
  }
  failures.push(`${asset.name} 为 ${asset.size} 字节，超过非 vendor 单 chunk 预算 ${budgets.nonVendor}`)
}

console.log(`JS chunks: ${assets.length}`)
for (const asset of assets.slice(0, 8)) {
  console.log(`  ${asset.name} ${asset.size} bytes`)
}
if (failures.length > 0) {
  console.error(failures.join('\n'))
  process.exit(1)
}
console.log('Bundle budget check passed.')
