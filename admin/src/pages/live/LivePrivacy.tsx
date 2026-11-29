import type { PageProps } from '../../App'
import { TicketInbox } from './LiveSupport'

export default function LivePrivacy(p: PageProps) {
  return <TicketInbox {...p} page="privacy" kinds={['export', 'delete']} title="Quyền riêng tư"
    sub="Yêu cầu bản sao hoặc xoá dữ liệu gửi từ app. Xoá cả tài khoản thì người dùng tự làm trong app, dữ liệu đám mây đi cùng." />
}
