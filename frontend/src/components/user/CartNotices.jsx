import { useCart } from '../../context/CartContext'

// Thông báo khi giỏ hàng bị đổi theo tồn kho (người khác vừa mua) hoặc món vừa hết hàng
export default function CartNotices() {
    const { notices, dismissNotices } = useCart()
    if (notices.length === 0) return null
    return (
        <div className="wrap">
            <div className="notice" role="alert">
                <b>Giỏ hàng của bạn vừa được cập nhật theo tồn kho</b>
                <ul>{notices.map(n => <li key={n.key}>{n.text}</li>)}</ul>
                <button type="button" className="btn ghost" onClick={dismissNotices}>Đã hiểu</button>
            </div>
        </div>
    )
}