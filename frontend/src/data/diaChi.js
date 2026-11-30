// Danh mục tỉnh/thành và phường/xã theo địa giới hành chính 2 cấp (từ 01/07/2025), API mở provinces.open-api.vn v2
const BASE = 'https://provinces.open-api.vn/api/v2'
const cache = new Map()

async function getJson(url) {
    if (cache.has(url)) return cache.get(url)
    const res = await fetch(url)
    if (!res.ok) throw new Error('HTTP ' + res.status)
    const data = await res.json()
    cache.set(url, data)
    return data
}

export const layTinh = () => getJson(`${BASE}/p/`)

export async function layXa(maTinh) {
    const t = await getJson(`${BASE}/p/${maTinh}?depth=2`)
    return t.wards ?? []
}

// So khớp tên không phân biệt hoa thường, dấu và tiền tố (Thành phố / Tỉnh / Phường / Xã / Thị trấn)
export const chuan = s => (s ?? '')
    .replace(/[đĐ]/g, 'd')
    .normalize('NFD').replace(/[\u0300-\u036f]/g, '')
    .toLowerCase()
    .replace(/^(thanh pho|tp\.?|tinh|phuong|xa|thi tran|dac khu)\s+/, '')
    .replace(/\s+/g, ' ')
    .trim()

export const timTheoTen = (list, ten) => {
    const c = chuan(ten)
    return c ? list.find(x => chuan(x.name) === c) : undefined
}