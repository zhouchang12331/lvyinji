import regionData from './data/address-regions.json'

export interface Region {
  value: string
  label: string
  children?: Region[]
}

export const provinces: Region[] = regionData
const groupingLabels = new Set(['市辖区', '县', '省直辖县级行政区划', '自治区直辖县级行政区划'])

export function regionPrefix(...regions: (Region | undefined)[]) {
  return [...new Set(regions.flatMap(region => region && !groupingLabels.has(region.label) ? [region.label] : []))].join('')
}

export function splitAddress(address: string) {
  const text = address.trim()
  let match = { province: '', city: '', district: '', detail: text }
  let matchedLength = 0
  for (const province of provinces) {
    if (!text.startsWith(province.label)) continue
    for (const city of province.children ?? []) {
      for (const district of city.children ?? []) {
        const prefix = regionPrefix(province, city, district)
        if (prefix.length <= matchedLength || !text.startsWith(prefix)) continue
        match = { province: province.value, city: city.value, district: district.value, detail: text.slice(prefix.length).trimStart() }
        matchedLength = prefix.length
      }
    }
  }
  return match
}
