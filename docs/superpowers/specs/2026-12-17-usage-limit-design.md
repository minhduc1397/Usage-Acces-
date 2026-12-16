# Thiết kế: App giới hạn giờ chơi cho bé (Android, OPPO/ColorOS)

Ngày: 2026-12-17 · Trạng thái: đã duyệt (2026-12-17)

## 1. Mục tiêu

Thay Family Link (vì Family Link làm app ngân hàng và VNeID không chạy) bằng một app nhỏ:

- Cài và chỉnh ngay trên máy của bé. Không cần app phụ huynh, tài khoản hay server, không xin quyền mạng.
- Chọn một số app (game, TikTok…) và đặt giới hạn tổng **1–2 giờ/ngày** cho từng app.
- Hết giờ: hiện màn hình khóa toàn màn hình đè lên app đó. Sang ngày mới thì tự đặt lại.
- **Mã PIN** của phụ huynh để: cho thêm giờ (15 phút / 30 phút / mở hẳn hôm nay), đổi cài đặt, gỡ app.
- Ghi lại các khoảng thời gian app bị tắt hoặc không chạy để phụ huynh xem.

## 2. Không làm

- Không làm cơ chế chống gỡ phức tạp. Bé đã bị cấm gỡ, và máy có khóa app sẵn của OPPO.
- **Không dùng AccessibilityService.** Đây là lý do app ngân hàng VN/VNeID từ chối chạy.
- Không dùng Device Owner, không reset máy.
- Không đồng bộ, không điều khiển từ xa, không chặn web.

## 3. Ràng buộc

- Máy OPPO chạy ColorOS. ColorOS hay tắt app chạy nền, nên app phải hướng dẫn bật "Cho phép chạy nền / Tự khởi động" và tắt tối ưu pin cho app.
- Giao diện sáng và gọn. Ít tốn pin và RAM: chỉ kiểm tra vài giây một lần khi màn hình đang bật, và dừng kiểm tra khi tắt màn hình.
- Quyền cần xin: Truy cập dữ liệu sử dụng (Usage Access), Hiển thị trên ứng dụng khác (overlay), thông báo (cho foreground service).
- Rủi ro chưa rõ: một số app ngân hàng có thể không chạy khi máy có app được cấp quyền overlay. **Vì vậy phải thử bản thử trên máy thật trước khi làm thêm tính năng.**

## 4. Cách tiếp cận

| | Cách A: Usage Access + overlay (**chọn**) | Cách B: Device Owner + `setPackagesSuspended` |
|---|---|---|
| Cài đặt | Cài APK, bật 2–3 quyền | Phải reset máy và cài bằng ADB |
| Chặn app | Mở màn hình khóa đè lên app khi hết giờ | Hệ thống tạm dừng hẳn app |
| Ảnh hưởng app ngân hàng | Ít: không có Accessibility, không quản lý thiết bị | Cao: app ngân hàng thường từ chối máy có Device Owner hoặc chính sách quản lý |
| Độ chắc chắn | Bé có thể thoát nhanh trước khi màn khóa hiện (trễ vài giây) | Rất chắc |

Chọn A vì không phải reset máy và ít rủi ro với app ngân hàng/VNeID nhất. Khoảng trễ vài giây chấp nhận được.

### Cách hoạt động (A)

1. Một foreground service (có thông báo nhỏ, luôn hiện) chạy khi màn hình đang bật. Cứ ~2 giây, service hỏi `UsageStatsManager.queryEvents` xem app nào đang ở trên cùng.
2. Nếu đó là app bị giới hạn, cộng thời gian vào bộ đếm của ngày hôm nay (lưu trong SharedPreferences, theo ngày).
3. Khi bộ đếm ≥ giới hạn (cộng giờ thưởng nếu có), mở `LockActivity` toàn màn hình. Quyền overlay cho phép mở activity từ nền trên Android 10+.
4. Trên màn khóa có nút "Về màn hình chính" và ô nhập PIN để cho thêm giờ.
5. Service tự khởi động lại khi bật máy (`BOOT_COMPLETED`). Mỗi lần chạy lại, service ghi khoảng thời gian bị gián đoạn vào nhật ký.

## 5. Các màn hình chính (bản đầy đủ)

1. **Cài đặt lần đầu**: đặt PIN, rồi bật từng quyền theo hướng dẫn kèm hình (Usage Access, overlay, chạy nền ColorOS, tắt tối ưu pin).
2. **Trang chính** (cần PIN): danh sách app bị giới hạn, mỗi dòng hiện "đã dùng / giới hạn" hôm nay. Có nút thêm app.
3. **Chọn app và giới hạn**: danh sách app đã cài, chọn app rồi chọn giới hạn (30p, 1h, 1h30, 2h hoặc tự nhập).
4. **Màn khóa**: "Hết giờ chơi hôm nay", nút về Home, nút "Phụ huynh" để nhập PIN rồi chọn +15p / +30p / mở hẳn hôm nay.
5. **Nhật ký**: các lần app bị tắt hoặc gián đoạn, giờ thưởng đã cho.

## 6. Bản thử (spike): làm trước, chỉ 3 việc

- Đếm giờ **1 app** được chọn bằng UsageStatsManager. Để thử nhanh, giới hạn có thể đặt từ 1 phút.
- Hết giờ thì hiện màn hình khóa đè lên app đó.
- Mở bằng PIN (cho thêm 15 phút).

Phụ huynh cài APK lên máy OPPO, cấp quyền, rồi kiểm tra **app ngân hàng và VNeID có còn chạy bình thường không**. Nếu ổn thì làm bản đầy đủ. Nếu không ổn thì tìm cách khác trước khi làm thêm.
