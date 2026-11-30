import { createContext, useContext, useEffect, useRef, useState } from 'react'
import api from '../api/axios'
import { useAuth } from './AuthContext'

const Ctx = createContext(null)
export const useCart = () => useContext(Ctx)

const KEY = 'cart'
const MAX = 99

const load = () => {
    try {
        const v = JSON.parse(localStorage.getItem(KEY))
        return Array.isArray(v) ? v.filter(l => l?.id && l?.q > 0) : []
    } catch {
        return []
    }
}

// Gộp giỏ trong máy với giỏ trên server: mỗi món lấy số lượng lớn hơn
const merge = (local, server) => {
    const m = new Map(local.map(l => [l.id, l.q]))
    server.forEach(s => m.set(s.idBienThe, Math.max(m.get(s.idBienThe) ?? 0, s.soLuong)))
    return [...m].map(([id, q]) => ({ id, q: Math.min(MAX, q) }))
}

export function CartProvider({ children }) {
    const { user } = useAuth()
    const [lines, setLines] = useState(load)       // [{ id: mã biến thể, q: số lượng }]
    const [details, setDetails] = useState({})      // mã biến thể -> thông tin mới nhất từ server
    const [loading, setLoading] = useState(false)
    const [open, setOpen] = useState(false)
    const [tick, setTick] = useState(0)
    const synced = useRef(false)
    const hadUser = useRef(false)
    const [notices, setNotices] = useState([])     // thông báo thay đổi tồn kho: [{ key, id, text }]
    const linesRef = useRef(lines)
    linesRef.current = lines
    const shown = useRef(new Set())                // món hết hàng đã báo rồi thì không báo lại mỗi lần tải

    // Đăng nhập: gộp giỏ trên server. Đăng xuất: xóa giỏ trong máy.
    useEffect(() => {
        synced.current = false
        if (!user) {
            if (hadUser.current) setLines([])
            hadUser.current = false
            return
        }
        hadUser.current = true
        let ignore = false
        api.get('/user/gio-hang')
            .then(({ data }) => {
                if (ignore) return
                setLines(local => merge(local, data))
                synced.current = true
            })
            .catch(() => {})
        return () => { ignore = true }
    }, [user?.id])

    // Lưu vào máy, và đẩy lên server nếu đã đăng nhập
    useEffect(() => {
        localStorage.setItem(KEY, JSON.stringify(lines))
        if (!user || !synced.current) return
        const t = setTimeout(() => {
            api.put('/user/gio-hang', lines.map(l => ({ idBienThe: l.id, soLuong: l.q }))).catch(() => {})
        }, 600)
        return () => clearTimeout(t)
    }, [lines, user?.id])

    // Hỏi server giá, tồn kho, ảnh hiện tại của các món trong giỏ
    useEffect(() => {
        if (lines.length === 0) { setDetails({}); return }
        let ignore = false
        setLoading(true)
        api.post('/public/gio-hang/xem', lines.map(l => ({ idBienThe: l.id, soLuong: l.q })))
            .then(({ data }) => { if (!ignore) setDetails(Object.fromEntries(data.map(d => [d.idBienThe, d]))) })
            .catch(() => {})
            .finally(() => { if (!ignore) setLoading(false) })
        return () => { ignore = true }
    }, [lines, tick])

    // Tồn kho thay đổi (người khác vừa mua): hạ số lượng xuống bằng tồn kho VÀ báo cho khách, không đổi âm thầm
    useEffect(() => {
        const ten = d => `${d.tenSanPham} (${d.mau?.ten ?? ''} / ${d.size})`
        const dieuChinh = []
        const hetHang = []
        linesRef.current.forEach(l => {
            const d = details[l.id]
            if (!d?.khaDung) return
            if (d.tonKho > 0) shown.current.delete(`het:${l.id}`)
            if (d.tonKho > 0 && l.q > d.tonKho) {
                dieuChinh.push({ id: l.id, tu: l.q, den: d.tonKho, d })
            } else if (d.tonKho === 0 && !shown.current.has(`het:${l.id}`)) {
                shown.current.add(`het:${l.id}`)
                hetHang.push({ id: l.id, d })
            }
        })
        if (dieuChinh.length === 0 && hetHang.length === 0) return

        if (dieuChinh.length > 0) {
            setLines(cur => cur.map(l => {
                const a = dieuChinh.find(x => x.id === l.id)
                return a && l.q > a.den ? { ...l, q: a.den } : l
            }))
        }
        const moi = [
            ...dieuChinh.map(a => ({
                key: `dc:${a.id}`, id: a.id,
                text: `${ten(a.d)}: kho chỉ còn ${a.den} sản phẩm nên số lượng trong giỏ đã được điều chỉnh từ ${a.tu} xuống ${a.den}.`,
            })),
            ...hetHang.map(h => ({
                key: `het:${h.id}`, id: h.id,
                text: `${ten(h.d)}: đã hết hàng, vui lòng xóa khỏi giỏ hoặc chọn sản phẩm khác.`,
            })),
        ]
        const keys = new Set(moi.map(n => n.key))
        setNotices(cur => [...cur.filter(n => !keys.has(n.key)), ...moi])
    }, [details])

    const add = (id, n = 1) => {
        setLines(cur => cur.some(l => l.id === id)
            ? cur.map(l => (l.id === id ? { ...l, q: Math.min(MAX, l.q + n) } : l))
            : [...cur, { id, q: Math.min(MAX, n) }])
        setOpen(true)
    }
    const setQty = (id, q) => setLines(cur => (q <= 0
        ? cur.filter(l => l.id !== id)
        : cur.map(l => (l.id === id ? { ...l, q: Math.min(MAX, q) } : l))))
    const remove = id => setLines(cur => cur.filter(l => l.id !== id))
    const clear = () => { setLines([]); setNotices([]) }
    const dismissNotices = () => setNotices([])
    const refresh = () => setTick(t => t + 1)

    const visibleNotices = notices.filter(n => lines.some(l => l.id === n.id))   // món đã xóa khỏi giỏ thì bỏ thông báo
    const items = lines.map(l => ({ id: l.id, soLuong: l.q, d: details[l.id] ?? null }))
    const count = lines.reduce((s, l) => s + l.q, 0)
    const total = items.reduce((s, i) => (i.d?.khaDung ? s + i.d.giaBan * i.soLuong : s), 0)
    const canCheckout = items.length > 0
        && items.every(i => i.d?.khaDung && i.d.tonKho > 0 && i.soLuong <= i.d.tonKho)

    return (
        <Ctx.Provider value={{ items, count, total, loading, canCheckout, open, setOpen, add, setQty, remove, clear, refresh, notices: visibleNotices, dismissNotices }}>
            {children}
        </Ctx.Provider>
    )
}