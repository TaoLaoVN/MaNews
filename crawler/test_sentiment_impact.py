import pytest
from summarizer import analyze_sentiment_and_impact


def test_positive_sentiment():
    title = "Kinh tế Việt Nam tăng trưởng khởi sắc và đạt kỷ lục mới"
    body = "Thị trường ghi nhận sự phục hồi mạnh mẽ với nhiều thành công và lợi nhuận tăng vọt của các doanh nghiệp."
    sentiment, impact = analyze_sentiment_and_impact(body, title=title, lang="vi")
    assert sentiment == "positive"


def test_negative_sentiment():
    title = "Vụ cháy gây thiệt hại nặng nề, cơ quan điều tra khởi tố bắt giữ đối tượng"
    body = "Vụ tai nạn khiến nhiều người tử vong và sụt giảm nghiêm trọng hoạt động khu vực."
    sentiment, impact = analyze_sentiment_and_impact(body, title=title, lang="vi")
    assert sentiment == "negative"


def test_high_impact():
    title = "Thủ tướng Chính phủ ban hành Nghị định khẩn cấp về lãi suất toàn quốc"
    body = "Ngân hàng Nhà nước chỉ đạo các đơn vị với quy mô hàng nghìn tỷ đồng nhằm ổn định thị trường."
    sentiment, impact = analyze_sentiment_and_impact(body, title=title, lang="vi")
    assert impact == "high"


def test_neutral_and_low_impact():
    title = "Hôm nay thời tiết dịu mát tại nhiều quận trung tâm"
    body = "Người dân tranh thủ đi dạo và tận hưởng không khí cuối tuần."
    sentiment, impact = analyze_sentiment_and_impact(body, title=title, lang="vi")
    assert sentiment == "neutral"
    assert impact == "low"
