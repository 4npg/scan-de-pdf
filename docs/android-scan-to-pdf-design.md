# Thiết kế app Android quét đề sang PDF

## Mục tiêu và phạm vi

- App dành cho học sinh và giáo viên cần lưu hoặc gửi đề dưới dạng PDF.
- Mỗi bộ đề có từ 1 đến 20 ảnh. Có thể chụp liên tiếp và nhập nhiều ảnh có sẵn vào cùng bộ đề.
- Mỗi ảnh tạo đúng một trang PDF. PDF có đủ trang theo thứ tự đã duyệt.
- Chữ nhỏ, dấu tiếng Việt, số mũ, công thức và nét mảnh phải còn đọc được trong PDF khi ảnh gốc đủ rõ.
- App xử lý offline, lưu ảnh trên thiết bị và không cần tài khoản. OCR, tìm kiếm trong PDF, đồng bộ đám mây và tách một ảnh thành nhiều trang nằm ngoài phạm vi bản đầu.

## Luồng sử dụng

1. **Thêm ảnh.** Người dùng chụp trực tiếp hoặc chọn ảnh có sẵn. Danh sách hiển thị số trang và số chỗ còn lại trong giới hạn 20 ảnh.
2. **Căn trang.** App đề xuất khung cắt và chỉnh phối cảnh khi nhận diện được mép giấy. Nếu mép giấy không rõ, app giữ toàn bộ ảnh. Người dùng có thể chỉnh bốn góc, xoay hoặc khôi phục ảnh gốc. Mặc định giữ màu để bảo toàn nét chì, biểu đồ và phần tô màu.
3. **Soát đề.** Người dùng xem hình thu nhỏ có số trang, mở từng trang để phóng to, kéo để đổi thứ tự và thay ảnh tại vị trí cũ nếu trang bị nhòe. Có thể xuất PDF trực tiếp từ màn hình này.
4. **Xuất PDF.** App tạo một PDF theo đúng thứ tự hiển thị. Người dùng có thể mở, lưu hoặc chia sẻ file. Nếu xuất lỗi, app giữ bộ đề và các chỉnh sửa để thử lại.

## Dữ liệu và xử lý lỗi

- Một bộ đề lưu danh sách trang theo thứ tự. Mỗi trang tham chiếu đến ảnh gốc và lưu riêng góc xoay, khung cắt đã chọn. Màn hình xem trước và file xuất dùng cùng các thông số chỉnh sửa.
- Khi gặp ảnh không đọc được hoặc chọn vượt số chỗ còn lại, app báo rõ ảnh nào chưa được thêm. Các trang hợp lệ đã có vẫn xuất hiện theo thứ tự hiện tại.
- Khi xuất, xử lý ảnh lần lượt để hạn chế bộ nhớ trên máy Android. Tạo file tạm trước khi lưu hoặc chia sẻ. Nếu trang nguồn không đọc được hay bộ nhớ lưu trữ không đủ, báo lỗi và giữ bộ đề để người dùng khắc phục.

## Giả định và tiêu chí nghiệm thu

- Bản đầu phục vụ một người xử lý một bộ đề mỗi lượt. Giả định có một người bảo trì. Dải phiên bản Android và thiết bị nghiệm thu sẽ được xác định khi chuẩn bị triển khai.
- Mục tiêu thử nghiệm là xuất bộ 20 ảnh trong khoảng 15 giây trên máy Android tầm trung. Chất lượng và thời gian cần đo trên thiết bị thật.
- Thử bộ 1, 15 và 20 trang, gồm ảnh chụp và ảnh nhập trộn lẫn. Đổi thứ tự, thay một trang rồi mở PDF để kiểm tra số lượng và thứ tự. Thử thêm ảnh thứ 21 để kiểm tra thông báo giới hạn.
- Kiểm tra ảnh nghiêng, mép giấy mờ, ảnh xoay và đề có số mũ, dấu tiếng Việt, nét chì hoặc chữ sát mép. Mở PDF và phóng to để đối chiếu ảnh gốc. Kiểm tra thao tác khôi phục nếu app đề xuất cắt sai.
- Thử xuất ở chế độ máy bay. Tạo lỗi ghi file, rồi kiểm tra ảnh gốc, thứ tự và chỉnh sửa vẫn đủ để xuất lại.

## Nhật ký quyết định

| Quyết định | Phương án đã cân nhắc | Lý do |
| --- | --- | --- |
| Dùng cả camera và ảnh có sẵn trong cùng bộ đề | Chỉ chụp hoặc chỉ nhập ảnh | Một đề có thể gồm cả ảnh đã nhận và trang cần chụp thêm. |
| Một ảnh tương ứng đúng một trang | Cho phép tách ảnh chứa nhiều trang | Ngoại lệ hầu như không gặp. Quy tắc cố định giúp đối chiếu số trang dễ dàng. |
| Tự căn trang và cho xem trước | Chỉnh tay từng ảnh hoặc tự xử lý rồi xuất ngay | Giảm thao tác với bộ đề dài và cho phép sửa khung cắt trước khi lưu. |
| Giữ màu và lưu ảnh gốc trong phiên làm việc | Áp bộ lọc mạnh mặc định hoặc ghi đè bằng ảnh đã xử lý | Bảo toàn nội dung có màu và cho phép hoàn tác khi cắt sai. |
