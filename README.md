# 📱 ỨNG DỤNG NHẬT KÝ SỐ

### 🎓 1. Lớp học phần

**Lớp học phần:** 126LTDD02

### 👨‍🏫 2. Giảng viên hướng dẫn

**Giảng viên:** ThS. Đỗ Phú Huy

### 👥 3. Nhóm thực hiện

**Nhóm:** 03

### 📌 4. Đề tài

**Xây dựng ứng dụng nhật ký số lưu trữ và quản lý hoạt động, khoảnh khắc cá nhân**

### 👨‍💻 5. Thành viên
**Nguyễn Hữu Tú** <br>
**Phan Mạnh Tùng**
### 📝 6. Mô tả đề tài

Ứng dụng **Nhật Ký Số** là ứng dụng di động giúp người dùng ghi lại, lưu trữ và quản lý các hoạt động, khoảnh khắc cá nhân trong cuộc sống hằng ngày.

Người dùng có thể viết nhật ký, ghi lại các hoạt động cùng thời gian bắt đầu và kết thúc, lưu những khoảnh khắc đáng nhớ bằng hình ảnh, ghi chú và cảm xúc.

Ứng dụng tích hợp **GPS** để ghi nhận hành trình di chuyển trong ngày và vị trí của các khoảnh khắc. Người dùng có thể xem lại hành trình trên bản đồ, từ đó dễ dàng nhớ lại mình đã đi đâu, thực hiện hoạt động gì và lưu lại những khoảnh khắc nào trong ngày.

Ngoài ra, ứng dụng hỗ trợ **quản lý nhật ký theo ngày, thư viện khoảnh khắc, tìm kiếm và thống kê thông tin cá nhân**.

### ✨ 7. Chức năng chính

- 📖 Viết, xem và chỉnh sửa nhật ký cá nhân.
- ⏱️ Tạo và quản lý hoạt động hằng ngày.
- 🕐 Ghi nhận thời gian bắt đầu, kết thúc và thời lượng hoạt động.
- 📸 Thêm khoảnh khắc bằng hình ảnh, cảm xúc và ghi chú.
- 📍 Lưu vị trí của hoạt động và khoảnh khắc bằng GPS.
- 🗺️ Ghi nhận và hiển thị hành trình trong ngày trên bản đồ.
- 📅 Xem lại nhật ký và hành trình theo ngày.
- 🖼️ Quản lý thư viện khoảnh khắc.
- 🔍 Tìm kiếm và lọc nhật ký, hoạt động, khoảnh khắc.
- 📊 Thống kê hoạt động và quá trình ghi nhật ký.

### 🛠️ 8. Công nghệ dự kiến sử dụng

- 🟣 **Ngôn ngữ:** Kotlin
- 🤖 **IDE:** Android Studio
- 🎨 **Thiết kế giao diện:** Figma
- 📍 **Bản đồ & vị trí:** GPS / Google Maps
- 📱 **Nền tảng:** Android

## Cấu trúc dự án
- frontend/ chứa project Android. Mở thư mục này trong Android Studio.
- backend/ chứa API ASP.NET Core và script SQL Server.

Build Android tại gốc repo bằng `.\frontend\gradlew.bat -p frontend :app:assembleDebug`.
Sau khi thêm API, build server bằng `dotnet build backend/NhatKySo.Backend.slnx`.
