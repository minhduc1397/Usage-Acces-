# Giờ Chơi

App Android nhỏ giới hạn giờ chơi game/TikTok cho trẻ, chạy trên chính máy của bé (thử trên OPPO/ColorOS).
App không dùng Trợ năng (Accessibility), không dùng Device Owner và không có quyền Internet.

- Thiết kế: [docs/superpowers/specs/2026-12-17-usage-limit-design.md](docs/superpowers/specs/2026-12-17-usage-limit-design.md)
- Hướng dẫn cài bản thử: [docs/HUONG-DAN-CAI-BAN-THU.md](docs/HUONG-DAN-CAI-BAN-THU.md)
- File APK bản thử: [dist/GioChoi-ban-thu-0.1.1-chandoan.apk](dist/GioChoi-ban-thu-0.1.1-chandoan.apk)

## Build

Cần JDK 17 và Android SDK (API 36). Lệnh build:

    ./gradlew assembleRelease

Bản release được ký bằng khóa đọc từ `keystore.properties` (không đưa lên repo). Nếu không có file này, Gradle chỉ tạo bản chưa ký.
