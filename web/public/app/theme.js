// Chạy trước khi vẽ trang để không chớp sai giao diện sáng/tối.
try {
  const theme = JSON.parse(localStorage.getItem("manews.theme"));
  if (theme === "dark" || theme === "light") document.documentElement.dataset.theme = theme;
} catch {
  // Không đọc được bộ nhớ trình duyệt: theo giao diện hệ thống.
}
