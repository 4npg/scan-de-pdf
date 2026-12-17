# Đưa Quét Đề PDF lên GitHub và tạo Release

Hướng dẫn này dùng PowerShell để đẩy mã nguồn và giao diện GitHub để đăng APK. APK debug hiện có phù hợp cho bản thử `v1.0.0-beta.1`. Nếu muốn phát hành bản ổn định, xem mục ký APK bên dưới.

## 1. Tạo repository

Trên GitHub, vào **New repository**, đặt tên `scan-de-pdf` và chọn **Public** hoặc **Private**. Để trống các tùy chọn tạo README, .gitignore và license khi khởi tạo. Repository cục bộ đã có README và .gitignore.

## 2. Đẩy mã nguồn

Mở PowerShell và thay `TEN_GITHUB` bằng username hoặc tên tổ chức của bạn.

```powershell
Set-Location 'C:\Users\Admin\Documents\bin\scan-de-pdf'
git init -b main
git add .
git status --short
```

Danh sách chuẩn bị commit gồm mã nguồn, tài liệu và Gradle Wrapper. `.gitignore` bỏ qua `.gradle/`, các thư mục `build/` và `local.properties`. Kiểm tra danh sách để tránh đưa ảnh đề, thông tin đăng nhập hoặc khóa ký lên GitHub.

```powershell
git commit -m "Initial release of Quet De PDF"
git remote add origin https://github.com/TEN_GITHUB/scan-de-pdf.git
git push -u origin main
```

Nếu Git yêu cầu danh tính commit, đặt `git config user.name "Tên của bạn"` và `git config user.email "Email của bạn"` trong thư mục dự án rồi chạy lại từ lệnh commit. Nếu cửa sổ đăng nhập xuất hiện lúc push, đăng nhập tài khoản có quyền ghi vào repository. Mở trang repo và kiểm tra nhánh `main` đã hiển thị mã nguồn. [Hướng dẫn của GitHub](https://docs.github.com/en/migrations/importing-source-code/using-the-command-line-to-import-source-code/adding-locally-hosted-code-to-github)

## 3. Đăng APK debug lên GitHub Releases

Sao chép APK đã build ra Desktop với tên dễ nhận biết. Lệnh này chạy trong thư mục `scan-de-pdf`.

```powershell
$desktop = [Environment]::GetFolderPath('DesktopDirectory')
$asset = Join-Path $desktop 'Quet-De-PDF-v1.0.0-beta.1-debug.apk'
Copy-Item -LiteralPath '.\app\build\outputs\apk\debug\app-debug.apk' -Destination $asset
Get-FileHash -Algorithm SHA256 -LiteralPath $asset
```

Nếu đã sửa mã nguồn sau lần build trước, chạy `.\gradlew.bat :app:assembleDebug :app:coreChecks :app:lintDebug` với JDK 17 và Android SDK được cấu hình trước khi sao chép APK.

1. Trên trang repository, vào **Releases → Draft a new release**.
2. Chọn **Choose a tag**, nhập `v1.0.0-beta.1` và chọn tạo tag mới. Đặt **Target** là `main`.
3. Đặt tiêu đề **Quét Đề PDF v1.0.0-beta.1** và dán nội dung bên dưới.
4. Kéo APK từ Desktop vào vùng đính kèm tệp. Chờ tệp hiện trong danh sách đính kèm.
5. Chọn **This is a pre-release**, rồi bấm **Publish release**.
6. Mở lại trang release và kiểm tra APK xuất hiện trong **Assets**. Đây là link gửi cho người cài thử. [Hướng dẫn về GitHub Releases](https://docs.github.com/en/repositories/releasing-projects-on-github/managing-releases-in-a-repository)

### Nội dung Release có thể sao chép

```markdown
## Quét Đề PDF

- Chụp hoặc nhập 1–20 ảnh trong cùng một bộ đề.
- Tự căn mép giấy, chỉnh khung cắt, xoay, thay ảnh và đổi thứ tự trang.
- Xuất một PDF offline, mỗi ảnh tương ứng một trang.

## Cài thử

Tải Quet-De-PDF-v1.0.0-beta.1-debug.apk trong mục Assets. Yêu cầu Android 9 trở lên.

Đây là bản thử nghiệm. Build và kiểm thử xuất PDF đã đạt. Camera, độ chính xác khi căn mép và tốc độ xuất 20 trang vẫn cần kiểm tra trên thiết bị thật.
```

## Khi muốn đăng bản ổn định có chữ ký riêng

Trong Android Studio, mở thư mục `scan-de-pdf` rồi chọn **Build → Generate Signed Bundle / APK → APK**. Tạo hoặc chọn keystore riêng, chọn biến thể **release**, rồi dùng APK có chữ ký đó làm tệp đính kèm cho release `v1.0.0`. Đồng bộ `versionName` và tăng `versionCode` trong `app/build.gradle` cho các bản cập nhật.

Lưu keystore và mật khẩu ở nơi riêng tư, có bản sao lưu. Dùng cùng khóa ký cho các bản cập nhật cài đè. Nếu máy đang cài bản debug ký bằng khóa khác, cần gỡ bản debug trước khi cài bản ký riêng. Hãy xuất và lưu các PDF cần giữ trước khi gỡ vì bản nháp nằm trong dữ liệu ứng dụng. [Hướng dẫn ký APK của Android](https://developer.android.com/studio/publish/app-signing.html)
