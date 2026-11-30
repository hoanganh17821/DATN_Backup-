import { useEffect, useState } from 'react'

// Ô nhập số lượng: gõ số rồi bấm Enter hoặc bấm ra ngoài để áp dụng.
// Số vượt tồn kho thì hạ xuống bằng tồn kho; để trống, gõ 0 hoặc chữ thì trả về số cũ.
export default function QtyInput({ value, max = 99, onChange }) {
    const [draft, setDraft] = useState(String(value))

    useEffect(() => { setDraft(String(value)) }, [value])

    const commit = () => {
        const n = parseInt(draft, 10)
        const hi = Math.min(99, max)
        if (!Number.isFinite(n) || n < 1 || hi < 1) { setDraft(String(value)); return }
        const q = Math.min(n, hi)
        setDraft(String(q))
        if (q !== value) onChange(q)
    }

    return (
        <input className="qin" type="text" inputMode="numeric" aria-label="Số lượng" maxLength={2}
               value={draft}
               onChange={e => setDraft(e.target.value.replace(/\D/g, ''))}
               onFocus={e => e.target.select()}
               onBlur={commit}
               onKeyDown={e => { if (e.key === 'Enter') e.currentTarget.blur() }} />
    )
}