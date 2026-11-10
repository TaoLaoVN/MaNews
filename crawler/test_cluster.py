import pytest
from cluster import (
    clean_words,
    extract_entities,
    is_duplicate_event,
    is_within_time_window,
    cluster_articles
)

def test_clean_words():
    words = clean_words("Giá xăng RON 95 giảm hơn 400 đồng một lít")
    assert "xăng" in words
    assert "giảm" in words
    assert "và" not in words

def test_extract_entities():
    ents = extract_entities("U23 Việt Nam thắng 3-0 trước U23 Thái Lan tại Gia Lai")
    assert "việt nam" in ents or "u23 việt nam" in ents or "thái lan" in ents
    assert "3-0" in ents

def test_is_within_time_window():
    t1 = "2026-11-10T10:00:00Z"
    t2 = "2026-11-10T16:00:00Z" # 6 hours apart
    t3 = "2026-11-11T04:00:00Z" # 18 hours apart
    
    assert is_within_time_window(t1, t2, max_hours=12) is True
    assert is_within_time_window(t1, t3, max_hours=12) is False

def test_is_duplicate_event():
    art1 = {
        "title": "U23 Việt Nam thắng thuyết phục 3-0 trước U23 Thái Lan",
        "takeaways": [
            "U23 Việt Nam giành chiến thắng 3-0 trước U23 Thái Lan nhờ cú đúp của Minh Tâm.",
            "U23 Việt Nam đã có màn trình diễn ấn tượng khi đánh bại U23 Thái Lan."
        ]
    }
    art2 = {
        "title": "U23 Việt Nam thắng đậm U23 Thái Lan, HLV Đinh Hồng Vinh tạm hài lòng",
        "takeaways": [
            "HLV Đinh Hồng Vinh tạm hài lòng khi U23 Việt Nam thắng 3-0 trước U23 Thái Lan ở trận ra quân.",
            "U23 Việt Nam có thế trận vượt trội trước kình địch U23 Thái Lan."
        ]
    }
    art_different = {
        "title": "Khi nào miền Trung giảm mưa lớn?",
        "takeaways": [
            "Mưa lớn ở miền Trung còn tiếp diễn trong 2 ngày tới rồi giảm dần.",
            "Các tỉnh từ Quảng Trị đến Quảng Nam có mưa to đến rất to."
        ]
    }
    
    is_dup, score = is_duplicate_event(art1, art2)
    assert is_dup is True
    assert score > 0.40
    
    is_dup_diff, score_diff = is_duplicate_event(art1, art_different)
    assert is_dup_diff is False
    assert score_diff < 0.20

def test_cluster_articles():
    recent = [
        {
            "id": "a_rec1",
            "title": "Giá xăng RON 95 giảm hơn 400 đồng một lít",
            "category_id": "kinh-te",
            "published_at": "2026-11-10T08:00:00Z",
            "takeaways": ["Từ 15h hôm nay giá xăng RON 95 giảm 420 đồng một lít xuống 20.850 đồng."],
            "cluster_id": "a_rec1"
        }
    ]
    
    new_items = [
        # Should join recent cluster a_rec1 (same event, same category, 2h later)
        {
            "id": "a_new1",
            "title": "Giá xăng dầu đồng loạt giảm lần thứ 3 liên tiếp",
            "category_id": "kinh-te",
            "published_at": "2026-11-10T10:00:00Z",
            "takeaways": ["Mỗi lít xăng RON 95 giảm hơn 400 đồng từ 15h ngày 10/11."]
        },
        # Different event, becomes new cluster leader
        {
            "id": "a_new2",
            "title": "U23 Việt Nam thắng 3-0 U23 Thái Lan",
            "category_id": "the-thao",
            "published_at": "2026-11-10T11:00:00Z",
            "takeaways": ["U23 Việt Nam thắng đậm U23 Thái Lan với tỷ số 3-0."]
        },
        # Same event as a_new2 in current batch, should join a_new2
        {
            "id": "a_new3",
            "title": "U23 Việt Nam thắng đậm U23 Thái Lan ở trận ra quân",
            "category_id": "the-thao",
            "published_at": "2026-11-10T12:00:00Z",
            "takeaways": ["Thầy trò HLV Đinh Hồng Vinh giành chiến thắng 3-0 thuyết phục."]
        }
    ]
    
    clustered = cluster_articles(new_items, recent, max_hours=12)
    
    assert clustered[0]["cluster_id"] == "a_rec1"
    assert clustered[1]["cluster_id"] == "a_new2"
    assert clustered[2]["cluster_id"] == "a_new2"
