import { useRef } from 'react'
import { App, Button, Modal, QRCode, Space, Typography } from 'antd'
import { DownloadOutlined, PrinterOutlined } from '@ant-design/icons'

// Use the existing persistent variant primary key; never store QR images.
export const variantQrValue = row => row?.id != null && /^[1-9]\d*$/.test(String(row.id)) ? `POLO:VAR:${row.id}` : ''

export function VariantQrCell({ row, onClick }) {
    const value = variantQrValue(row)
    if (!value) return <Typography.Text type="secondary">Chưa có mã</Typography.Text>
    return <button type="button" aria-label={`Xem QR ${row.maAoChiTiet || row.id}`} onClick={onClick} style={{border:0,background:'transparent',padding:0,cursor:'pointer',display:'inline-flex',flexDirection:'column',alignItems:'center',gap:2}}>
        <QRCode value={value} size={72} marginSize={4} bordered={false} color="#111111" bgColor="#ffffff"/>
        <span style={{fontSize:12,color:'#1c2847'}}>Xem QR</span>
    </button>
}

export default function VariantQrDialog({ rows, onClose }) {
    const { message } = App.useApp()
    const area = useRef(null)
    const valid = rows.filter(variantQrValue)
    const images = () => {
        const canvases = Array.from(area.current?.querySelectorAll('canvas') || [])
        if (canvases.length !== valid.length || canvases.some(c => !c.width || !c.height)) throw new Error('Mã QR chưa sẵn sàng, vui lòng thử lại')
        return canvases.map(c => c.toDataURL('image/png'))
    }
    const download = () => {
        try {
            const [url] = images()
            const a = document.createElement('a')
            a.href = url
            a.download = `QR_${String(valid[0].maAoChiTiet || valid[0].id).replace(/[^a-zA-Z0-9_-]/g,'_')}.png`
            a.click()
        } catch(e) { message.error(e.message || 'Không tải được mã QR') }
    }
    const print = () => {
        let urls
        try { urls = images() } catch(e) { message.error(e.message); return }
        const w = window.open('', '_blank', 'width=900,height=700')
        if (!w) { message.warning('Trình duyệt đang chặn cửa sổ in. Vui lòng cho phép popup.'); return }
        try {
            const doc = w.document
            doc.title = 'POLO HOUSE - Tem QR biến thể'
            const style = doc.createElement('style')
            style.textContent = '@page{margin:8mm}body{font-family:Arial,sans-serif;margin:0;color:#111}.labels{display:grid;grid-template-columns:repeat(auto-fill,50mm);gap:3mm}.label{box-sizing:border-box;width:50mm;min-height:45mm;border:1px dashed #bbb;padding:2mm;text-align:center;break-inside:avoid;overflow-wrap:anywhere;font-size:10px}.label img{display:block;width:26mm;height:26mm;margin:1mm auto}.brand{font-weight:bold;font-size:11px}.sku{font-weight:bold;font-size:10px}@media print{.label{border-color:#ddd}}'
            doc.head.appendChild(style)
            const grid = doc.createElement('div'); grid.className = 'labels'; doc.body.appendChild(grid)
            const ready = valid.map((row,i) => {
                const label = doc.createElement('div'); label.className = 'label'; grid.appendChild(label)
                const line = (value,cls) => { const el = doc.createElement('div'); el.className = cls || ''; el.textContent = value; label.appendChild(el) }
                line('POLO HOUSE','brand'); line(row.tenAo || 'Biến thể sản phẩm')
                const img = doc.createElement('img'); img.alt = 'QR biến thể'; label.appendChild(img)
                const loaded = new Promise((resolve,reject) => { img.onload=resolve; img.onerror=reject; img.src=urls[i] })
                line(row.maAoChiTiet || `ID ${row.id}`,'sku'); line(`${row.tenMau || '—'} / ${row.tenKichThuoc || '—'}`)
                return loaded
            })
            Promise.all(ready).then(() => { if (!w.closed) { w.focus(); w.print() } }).catch(() => { if (!w.closed) w.close(); message.error('Không tải được hình QR để in') })
        } catch { w.close(); message.error('Không mở được bản in tem QR') }
    }
    return <Modal title={valid.length > 1 ? `In tem QR (${valid.length} biến thể)` : 'Mã QR biến thể sản phẩm'} open={valid.length > 0} onCancel={onClose} width={valid.length > 1 ? 760 : 440} destroyOnHidden footer={<Space><Button onClick={onClose}>Đóng</Button>{valid.length===1 && <Button icon={<DownloadOutlined/>} onClick={download}>Tải PNG</Button>}<Button type="primary" icon={<PrinterOutlined/>} onClick={print}>In {valid.length > 1 ? `${valid.length} tem` : 'tem QR'}</Button></Space>}>
        <Typography.Paragraph type="secondary">QR nhận diện ID biến thể. Giá và tồn kho được lấy từ hệ thống khi bán hàng.</Typography.Paragraph>
        <div ref={area} style={{display:'grid',gridTemplateColumns:valid.length>1?'repeat(auto-fit,minmax(190px,1fr))':'1fr',gap:12,maxHeight:'55vh',overflowY:'auto'}}>
            {valid.map(row => <div key={row.id} style={{display:'flex',flexDirection:'column',alignItems:'center',gap:6,textAlign:'center',padding:12,border:'1px solid #eee',borderRadius:8,overflowWrap:'anywhere'}}>
                <b>{row.tenAo || 'Biến thể sản phẩm'}</b><QRCode value={variantQrValue(row)} size={valid.length>1?160:256} bgColor="#ffffff" color="#111111" errorLevel="M" marginSize={4} bordered={false} type="canvas"/>
                <b>{row.maAoChiTiet || `ID ${row.id}`}</b><span>{row.tenMau || '—'} / {row.tenKichThuoc || '—'}</span>
            </div>)}
        </div>
    </Modal>
}
