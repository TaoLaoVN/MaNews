# Điều khoản và robots.txt của từng nguồn tin

Mục đích: lưu bằng chứng thiện chí khi dùng RSS của từng báo, và là danh sách việc cần làm trước khi phát hành.

**Ngày kiểm tra: 13/11/2026 (The Verge, Ars Technica, arXiv, Hugging Face: 7/12/2026).** Chỉ ghi những gì đã đọc thật ở các trang nêu bên dưới; chỗ nào không tìm thấy thì ghi "không tìm thấy". Đây **không phải ý kiến pháp lý**: kết luận là cách đọc của người kiểm tra, cần luật sư xác nhận nếu app có doanh thu hoặc nhận khiếu nại.

Cách app dùng nội dung (để đối chiếu với điều khoản): đọc RSS, tải toàn văn bài để chấm điểm, **chỉ lưu và hiển thị** vài câu chính, kèm tên nguồn và liên kết về bài gốc. Với báo ngoại ngữ, các câu đó được **dịch sang tiếng Việt bằng AI** (Gemini; Muse nếu bật).

## Tóm tắt kết luận

| Nguồn | Kết luận | Lý do chính |
| :--- | :--- | :--- |
| BBC News | **Cấm nếu không xin phép** (rõ ràng nhất) | Mọi "business use" của RSS cần xin phép và có thể mất phí; dùng nội dung cho AI hoặc phân tích bằng máy cần xin phép; không được sửa nội dung feed |
| TechCrunch | **Cấm** với dịch, tóm lược, AI | Feed chỉ được hiển thị nguyên trạng kèm nguồn và liên kết; điều khoản cấm dịch và tạo tác phẩm phái sinh |
| The Verge (Vox Media) | **Cấm** với cách dùng hiện tại (bổ sung 7/12/2026) | Cấm robot/scraper, cấm sao chép, tạo tác phẩm phái sinh hoặc dùng thương mại nếu chưa có văn bản cho phép; robots.txt không cấm bot thường |
| Ars Technica (Condé Nast) | **Cấm** với cách dùng hiện tại (bổ sung 7/12/2026) | Chỉ cho dùng cá nhân phi thương mại; cấm crawl, scrape, dịch, tác phẩm phái sinh và mọi dùng cho AI nếu chưa có văn bản đồng ý; robots.txt đọc không được (CAPTCHA) |
| arXiv (cs.AI) | **Dùng được với metadata** (bổ sung 7/12/2026) | Tiêu đề và tóm tắt theo CC0, cho phép lưu và biến đổi; toàn văn bài thì không (bản quyền thuộc tác giả). RSS giới hạn 1 yêu cầu mỗi 3 giây |
| Hugging Face (blog) | **Chưa rõ** (bổ sung 7/12/2026) | Không thấy điều khoản cấm thu thập hay dịch, `robots.txt` cho phép tất cả; nhưng bài do nhiều tác giả viết, giấy phép từng bài không rõ |
| Lenta.ru | **Cấm** với cách dùng hiện tại | Dịch là tác phẩm phái sinh; cấm bot thu thập tự động nếu chưa được phép; chỉ cho trích tối đa 300 ký tự |
| Meduza | **Chưa rõ**, mặc định cần xin phép | Cấm đăng lại nếu chưa có phép, trừ bài phát hành theo CC BY (phải kiểm tra từng bài) |
| VnExpress | **Chưa rõ** | RSS miễn phí cho cá nhân và tổ chức phi lợi nhuận; dùng thương mại cần văn bản đồng ý |
| Tuổi Trẻ | **Chưa rõ** | Cùng điều khoản RSS với VnExpress; trang điều khoản chung trả 404 |
| Dân Trí | **Chưa rõ**, nghiêng về cấm nếu thương mại | RSS miễn phí cho cá nhân và tổ chức phi lợi nhuận; cấm sao chép nếu không có văn bản đồng ý |
| VietnamNet | **Cần văn bản đồng ý** | Chân trang ghi chỉ được phát hành lại thông tin khi có đồng ý bằng văn bản; không có điều khoản RSS |
| Thanh Niên | **Chưa rõ** | Cho dùng lại nếu ghi nguồn rõ ràng, nhưng chân trang lại cấm sao chép nếu không có văn bản đồng ý |

Chưa nguồn nào nhắc đến việc AI huấn luyện hay dịch bằng AI, ngoài các điều khoản chung về sao chép, dịch và tác phẩm phái sinh nêu bên dưới.

---

## Chi tiết từng nguồn

### BBC News (`feeds.bbci.co.uk/news/*`) — cấm nếu không xin phép
Trang đã đọc (bằng trình duyệt, vì công cụ đọc web bị chặn):
* `bbc.co.uk/news/10628494` (trang cũ về RSS, ghi cập nhật 2011): khuyến khích dùng feed trên website nếu ghi nguồn đúng ("BBC News" hoặc "bbc.co.uk/news"), không dùng logo, BBC giữ quyền ngăn việc phân phối.
* `bbc.co.uk/usingthebbc/terms/can-i-use-bbc-content/` (cập nhật 28/7/2025): cần xin phép để dùng nội dung, và để dùng "anything plucked from our services to develop or train artificial intelligence or to do computer analysis". Với cá nhân: không được "pluck metadata" từ nội dung hoặc RSS; được đưa feed lên website nếu không sửa feed, ghi nguồn kèm liên kết ở nơi dễ thấy, không thêm logo. Không cho dùng ảnh của BBC News cho mục đích thương mại.
* `bbc.co.uk/usingthebbc/terms/can-i-use-bbc-content-for-my-business/` (cập nhật 24/10/2022): mọi "business use" của RSS cần xin phép trước và có thể phải trả phí. "Business use" gồm dùng để kiếm lợi nhuận, và cả mục đích giáo dục, phi lợi nhuận, chính phủ.
* robots.txt: chưa đọc được.

Đối chiếu: app tải toàn văn bài, **dịch và tóm lược bằng AI** nên vượt quá việc "hiển thị nguyên trạng feed", và rơi vào phần "AI hoặc phân tích bằng máy" cần xin phép. **Khuyến nghị: tắt BBC cho đến khi có phép.**

### TechCrunch (`techcrunch.com/feed/`) — cấm với dịch, tóm lược, AI
Trang đã đọc: `techcrunch.com/rss-terms-of-use/`, `techcrunch.com/terms-of-service/` (hiệu lực 1/5/2025), `techcrunch.com/robots.txt`. (`/terms` không tồn tại.)
* RSS: cho dùng "trong ứng dụng như trình đọc tin", chỉ được hiển thị nội dung có trong feed, phải ghi nguồn TechCrunch và liên kết tới bài đầy đủ, cấm sửa nội dung feed, cấm quảng cáo trong feed, TechCrunch có thể dừng feed bất cứ lúc nào.
* Điều khoản chung: dịch vụ chỉ "cho mục đích cá nhân phi thương mại"; cấm robot, spider, scraper sao chép dữ liệu; cấm sửa, sao chép, đăng lại, **dịch**, tạo tác phẩm phái sinh nếu chưa được phép. Nội dung của Associated Press bị hạn chế riêng.
* robots.txt: cấm toàn bộ website với các bot AI (`anthropic-ai`, `ClaudeBot`, `GPTBot`, `CCBot`, `cohere-ai`, `Diffbot`, `Bytespider`... ); nhóm `*` chỉ chặn `/wp-admin/`, `/search/`... 

Đối chiếu: hiển thị nguyên trạng có ghi nguồn thì phù hợp, nhưng **dịch và tóm lược thì bị cấm** nếu chưa được phép. **Khuyến nghị: tắt TechCrunch, hoặc xin phép.**

### The Verge (`theverge.com/rss/ai-artificial-intelligence/index.xml`) — cấm với cách dùng hiện tại
Kiểm tra ngày 7/12/2026. Trang đã đọc: `voxmedia.com/legal/terms-of-use` (Terms of Use của Vox Media, áp dụng cho The Verge, cập nhật và hiệu lực 6/7/2026), `theverge.com/robots.txt`. Không tìm thấy điều khoản RSS riêng.
* Mục cấm: không dùng "robot, spider, rover, scraper" hay công cụ khai thác dữ liệu, kể cả thủ công, để theo dõi, lưu, trích xuất hay sao chép dữ liệu từ dịch vụ.
* Nội dung "không được sao chép, sửa, tái bản, đăng lại, truyền hay phân phối" nếu chưa có văn bản cho phép của Vox Media; mục 15: cấm sao chép, tạo tác phẩm phái sinh, bán lại, phân phối hay **dùng thương mại** bất kỳ nội dung nào, trừ việc giữ và chia sẻ cho mục đích phi thương mại của chính mình.
* robots.txt: chặn nhiều bot AI và bot thu thập (kể cả `anthropic-ai`), chỉ cho `/sp/`; cho phép `Amazonbot`, `Applebot`, `GPTBot`. Nhóm `*` (bao gồm crawler của MaNews) chỉ chặn `/admin`, `/login`, `/search`, `/account`, `/share`... , tức robots.txt **không cấm** lấy RSS và bài viết.

Đối chiếu: robots.txt cho phép, nhưng điều khoản cấm robot, sao chép và tác phẩm phái sinh nên việc tải toàn văn, dịch và tóm lược bằng AI không có cơ sở. **Khuyến nghị: tắt The Verge, hoặc xin phép Vox Media.**

### Ars Technica (`arstechnica.com/ai/feed/`) — cấm với cách dùng hiện tại
Kiểm tra ngày 7/12/2026. Ars Technica thuộc Condé Nast. Trang `arstechnica.com/robots.txt` và `/terms-of-service/` bị chặn bằng CAPTCHA (HTTP 405), **không đọc được và không vượt qua**; điều khoản đọc từ `condenast.com/user-agreement` (User Agreement của Condé Nast, áp dụng cho các dịch vụ của họ; chưa xác nhận trực tiếp trên trang Ars Technica).
* Dịch vụ chỉ cho "mục đích cá nhân, phi thương mại"; phần dùng cho phát triển, huấn luyện, tinh chỉnh hay grounding (kể cả RAG) mô hình AI không được coi là phi thương mại nếu chưa có văn bản đồng ý.
* Cấm crawl, harvest, scrape, index, lưu hay đăng lại nội dung bằng cách tự động hoặc thủ công, trừ việc lập chỉ mục cho công cụ tìm kiếm, kể cả cho mục đích khai thác dữ liệu hoặc AI.
* Cấm sao chép, sửa, **dịch**, tạo tác phẩm phái sinh từ nội dung.
* Nội dung phát qua RSS chịu cùng điều khoản như mọi nội dung khác, chỉ dùng trong phạm vi được cho phép.
* robots.txt: **chưa đọc được**.

Đối chiếu: tải toàn văn, dịch và tóm lược bằng AI trong app có doanh thu hoặc phát hành công khai vi phạm các mục trên nếu chưa có phép. Việc feed bị WAF chặn bằng CAPTCHA cũng cho thấy họ hạn chế truy cập tự động; lần lấy feed bằng curl đã chạy được nhưng có thể bị chặn bất cứ lúc nào. **Khuyến nghị: tắt Ars Technica, hoặc xin phép Condé Nast.**

### arXiv cs.AI (`rss.arxiv.org/rss/cs.AI`) — dùng được với metadata
Kiểm tra ngày 7/12/2026. Trang đã đọc: `info.arxiv.org/help/api/tou.html` (Terms of Use cho API, gồm RSS), `info.arxiv.org/help/license/index.html`, `arxiv.org/robots.txt`.
* Metadata mô tả bài (tiêu đề, tóm tắt...) theo **CC0 1.0**: được lấy, lưu, biến đổi và chia sẻ, kể cả dịch.
* **Toàn văn bài (e-print) vẫn có bản quyền**, thuộc tác giả hoặc nhà xuất bản; arXiv không phải chủ bản quyền. Phân phối lại cần phép của chủ bản quyền, trừ bài nộp theo giấy phép Creative Commons. Dùng toàn văn chỉ cho phép "cho mục đích cá nhân hoặc nghiên cứu".
* Giới hạn tốc độ: với RSS, **không quá 1 yêu cầu mỗi 3 giây**, một kết nối mỗi lần, áp dụng cho toàn bộ máy của bạn. Cố vượt giới hạn có thể bị chặn.
* robots.txt: `Crawl-delay: 15`, cho phép `/abs`, `/pdf`, `/html`, chặn `/e-print`, `/src`, `/find`...; ghi rõ "indiscriminate automated downloads are not permitted".

Đối chiếu: dịch và hiển thị tóm tắt từ RSS là phù hợp (CC0). **Không nên tải toàn văn PDF hoặc trang bài để chấm điểm hay tạo câu chính**, vì phần đó chịu bản quyền; chỉ dùng tóm tắt trong feed và giãn cách tối thiểu 15 giây nếu có tải trang `/abs`. Hiện `fetcher.py` tải trang bài (`/abs/...`, chỉ chứa tóm tắt, không phải PDF) cho mọi nguồn và **không giãn cách 15 giây** cho arXiv, nên chưa tuân thủ `Crawl-delay` trong robots.txt; cần sửa hoặc chỉ dùng tóm tắt trong feed. Feed rỗng vào thứ Bảy và Chủ nhật.

### Hugging Face blog (`huggingface.co/blog/feed.xml`) — chưa rõ
Kiểm tra ngày 7/12/2026. Trang đã đọc: `huggingface.co/terms-of-service` (hiệu lực 15/9/2022), `huggingface.co/content-guidelines`, `huggingface.co/robots.txt`.
* Điều khoản chủ yếu quy định tài khoản, dịch vụ và nội dung người dùng đăng; **không tìm thấy** điều khoản cấm thu thập tự động, sao chép, dịch hay tạo tác phẩm phái sinh từ bài blog, cũng không tìm thấy điều khoản riêng cho RSS.
* robots.txt: `User-agent: *` với `Allow: /`, không chặn gì.
* Bài blog do nhiều tác giả (cá nhân, công ty, cộng đồng) đăng; giấy phép từng bài không được nêu và chưa kiểm tra. Mặc định bản quyền thuộc tác giả.

Đối chiếu: không có điều khoản cấm rõ ràng và robots.txt cho phép, nhưng cũng không có giấy phép cho phép dịch hay tóm lược, nên **chưa rõ** chứ chưa phải được phép. **Khuyến nghị: giữ nguồn nhưng chỉ hiển thị vài câu chính kèm tên nguồn và liên kết; liên hệ Hugging Face nếu phát hành công khai.**

### Lenta.ru (`lenta.ru/rss/news/*`) — cấm với cách dùng hiện tại
Trang đã đọc: `lenta.ru/legal/`, `lenta.ru/info/posts/terms_of_use/` (Điều kiện sử dụng, sửa đổi 1/7/2026), `lenta.ru/robots.txt`. (Không tìm thấy trang điều khoản RSS riêng.)
* Dịch vụ dành cho "mục đích cá nhân phi thương mại".
* Quy tắc sử dụng, mục 4: cấm script, bot, crawler thu thập thông tin nếu chưa có phép; cấm sửa đổi, chuyển cho bên thứ ba, hoặc tạo sản phẩm phái sinh từ nội dung (dịch thuật được coi là phái sinh).
* Được trích tối đa **300 ký tự** (không tính dấu câu), bắt buộc ghi chủ sở hữu quyền và nguồn. Không dùng ảnh nếu chưa có đồng ý.
* robots.txt: có luật riêng cho Yandex và Googlebot, nhóm `*` chặn `/search`, `/auth`, `/comments`..., không có luật cho bot AI.

Đối chiếu: vài câu chính được dịch cho mỗi bài vượt giới hạn 300 ký tự, và việc thu thập bằng crawler thuộc diện cấm nếu chưa có phép. **Khuyến nghị: tắt Lenta, hoặc xin phép.**

### Meduza (`meduza.io/rss/all`) — chưa rõ
Trang đã đọc: `meduza.io/en/pages/about` (mục "Rules for using our content"), `meduza.io/robots.txt`. Chưa tìm thấy bản tiếng Nga của điều khoản và điều khoản riêng cho RSS.
* Không được đăng lại nội dung nếu chưa có đồng ý từ tòa soạn.
* Meduza "thường xuyên" phát hành nội dung theo giấy phép **CC BY**: được đăng lại không cần xin phép nhưng phải ghi tác giả và nguồn (không áp dụng cho ảnh). Trang không nói bài nào thuộc CC BY, nên phải kiểm tra từng bài.
* robots.txt chỉ chặn `/insite/` và `/embed/`. Không có điều khoản về thu thập tự động hay AI của bên thứ ba (Meduza tự dùng AI dịch sang tiếng Anh).

Đối chiếu: nếu giữ Meduza thì chỉ nên giữ bài ghi rõ CC BY và ghi tác giả, điều crawler hiện **chưa** làm. **Khuyến nghị: tắt cho đến khi có cách nhận biết bài CC BY, hoặc xin phép.**

### VnExpress — chưa rõ
Trang đã đọc: `vnexpress.net/rss` (mục Điều khoản sử dụng), `vnexpress.net/dieu-khoan-su-dung` (cập nhật 16/3/2023), `vnexpress.net/robots.txt`.
* RSS: cung cấp **miễn phí cho cá nhân và tổ chức phi lợi nhuận**, yêu cầu "cung cấp rõ các thông tin cần thiết" khi dùng, VnExpress có thể yêu cầu ngừng cung cấp bất cứ lúc nào. Không nói về dùng thương mại.
* Điều khoản chung (mục Bản quyền và thương hiệu): sao chép hoặc phân phối nội dung "vì mục đích thương mại" mà không có văn bản đồng ý trước là xâm phạm quyền.
* robots.txt: `User-agent: *` cho phép tất cả, không có độ trễ; cấm một số bot cụ thể (Scrapy, Diffbot...).
* Liên hệ: `bandoc@vnexpress.net` (góp ý và dữ liệu cá nhân, chưa phải kênh cấp phép).

### Tuổi Trẻ — chưa rõ
Trang đã đọc: `tuoitre.vn/rss.htm`, `tuoitre.vn/robots.txt`. (`/dieu-khoan-su-dung` trả 404; chưa đọc trang thông tin tòa soạn.)
* RSS: cùng nội dung với VnExpress: miễn phí cho cá nhân và tổ chức phi lợi nhuận, phải ghi rõ thông tin cần thiết, có thể yêu cầu ngừng bất cứ lúc nào.
* Chân trang: Tuổi Trẻ giữ bản quyền nội dung. Không thấy điều khoản cho phép dùng lại.
* robots.txt: `User-agent: *` cho phép tất cả, chặn `/tim-kiem.htm`, `/print/`...; không chặn đường dẫn RSS.
* Liên hệ: `tto@tuoitre.com.vn` (chưa phải kênh cấp phép).

### Dân Trí — chưa rõ, nghiêng về cấm nếu thương mại
Trang đã đọc: `dantri.com.vn/rss.htm`, `dantri.com.vn/lien-he.htm`, `dantri.com.vn/robots.txt` (đọc đủ).
* RSS: miễn phí cho cá nhân và tổ chức phi lợi nhuận, yêu cầu cung cấp rõ thông tin cần thiết (không nói cụ thể), có thể yêu cầu ngừng bất cứ lúc nào.
* Chân trang: cấm sao chép dưới mọi hình thức nếu không có chấp thuận bằng văn bản.
* robots.txt: **đã làm rõ điều chưa rõ hôm trước:** các bot AI (GPTBot, ClaudeBot, cohere-ai, OAI-SearchBot, PerplexityBot...) chỉ có `Crawl-delay: 1` và **không bị chặn**. Nhóm `*` chặn một số đường dẫn tìm kiếm và `/print-*.htm`.
* Liên hệ: `info@dantri.com.vn`.

### VietnamNet — cần văn bản đồng ý
Trang đã đọc: `vietnamnet.vn/robots.txt`, trang chủ (chân trang). (`/rss` và `/dieu-khoan-su-dung` đều trả 404; không tìm thấy điều khoản RSS.)
* Chân trang: chỉ được phát hành lại thông tin từ website này khi có đồng ý bằng văn bản của báo.
* robots.txt: `User-agent: *` cho phép tất cả, chặn `/tim-kiem?`, `/sportapi`; không có luật cho bot AI.
* Liên hệ: `vietnamnet@vietnamnet.vn`.

### Thanh Niên — chưa rõ
Trang đã đọc: `thanhnien.vn/rss.html` (Điều kiện sử dụng), `thanhnien.vn/robots.txt`, `thanhnien.vn/thong-tin-toa-soan.html`. (`/dieu-khoan-su-dung` không phải điều khoản của báo.)
* RSS: khi dùng lại tin của Báo Thanh Niên phải ghi rõ nguồn, nội dung ghi là "Theo Báo Thanh Niên" hoặc "Báo Thanh Niên". Không nói về thương mại, AI hay thu thập.
* Chân trang: cấm sao chép dưới mọi hình thức nếu không có văn bản đồng ý. Hai điều này mâu thuẫn nhau nên chưa rõ.
* robots.txt: `User-agent: *` cho phép tất cả, chặn `/tim-kiem.htm`, `/news-*.htm`.
* Liên hệ: `toasoan@thanhnien.vn`.
* **Việc app có thể làm ngay:** hiển thị tên nguồn là "Báo Thanh Niên" (hiện là "Thanh Niên") cho đúng cách ghi nguồn báo yêu cầu.

---

## Việc cần làm
1. **Quyết định cho nhóm nguồn ngoại ngữ** (BBC, TechCrunch, Lenta, Meduza): theo bảng trên đều cấm hoặc chưa rõ với việc dịch và tóm lược. Hoặc tắt (`is_active = 0`), hoặc xin phép bằng văn bản. Việc tắt cũng giải quyết luôn điểm nghẽn dịch quốc tế.
2. **Nhóm báo trong nước**: xin **văn bản đồng ý** (email cho các địa chỉ liên hệ ở trên), nói rõ app chỉ hiển thị vài câu chính kèm tên nguồn và liên kết về bài gốc, app miễn phí hay thu phí. Điều khoản RSS cho "tổ chức phi lợi nhuận", nên tình trạng thương mại của app là yếu tố quyết định. Ghi câu trả lời và ngày vào file này.
3. Ghi lại bản chụp hoặc ngày đọc của các trang điều khoản (nội dung có thể đổi).
4. Kiểm tra lại định kỳ (mỗi quý) và khi thêm nguồn mới.
5. Nếu app có doanh thu (quảng cáo, đăng ký) thì hỏi luật sư trước.

## Quy trình gỡ nguồn hoặc gỡ bài khi có yêu cầu
* **Gỡ cả nguồn:** đặt `is_active = 0` cho nguồn trong D1. API ngừng trả bài của nguồn đó (cache 5 phút), và `/feed` trả danh sách nguồn đang hoạt động để app xóa bài tương ứng khỏi cache Room.
* **Gỡ một bài:** lệnh ẩn hoặc xóa theo id bài trong bot Telegram (xem `docs/huong-dan-telegram-bot.md`), hoặc endpoint nội bộ `POST /internal/moderate`. App xóa bài khỏi cache trên máy ở lần làm mới feed kế tiếp.
