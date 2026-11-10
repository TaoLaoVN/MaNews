import re
import math
from typing import List, Dict, Tuple, Optional
import networkx as nx

# Stopwords for Vietnamese syllable-level filtering
VI_STOPWORDS = {
    "và", "là", "của", "các", "những", "có", "trong", "được", "với", "cho",
    "về", "khi", "ở", "từ", "đã", "sẽ", "đang", "đến", "ra", "lại", "theo",
    "này", "đó", "thì", "mà", "như", "để", "do", "bởi", "bị", "hay", "hoặc",
    "nhưng", "cũng", "thế", "vì", "nếu", "nên", "vào", "cùng", "qua", "lên",
    "người", "việc", "ngày", "năm", "tháng", "rất", "nhiều", "quá", "ít", "hơn",
    "hết", "cả", "chỉ", "mới", "vừa", "tại", "nơi", "đây", "kia", "đó"
}

# Regex patterns
RE_ABBREVIATIONS = re.compile(
    r'\b(TP|ThS|TS|GS|PGS|BS|HĐND|UBND|VND|USD|NXB|TT|BT|TAND|VKSND|BQP|BCA|BTC|tr)\.',
    re.IGNORECASE
)
RE_DECIMAL_NUMBER = re.compile(r'\b\d+([.,]\d+)+\b')

RE_METRIC = re.compile(
    r'(\d+([.,]\d+)?\s*(%|phần trăm|đồng|USD|EUR|tỷ|triệu|nghìn|vạn|km|m|ha|m2|kg|tấn|tuổi|năm|tháng|ngày|giờ|phút))'
    r'|(\b\d{4}\b)',
    re.IGNORECASE
)

RE_QUOTE = re.compile(
    r'([“"«][^”"»]{8,}[”"»])'
    r'|(\b(cho biết|nhấn mạnh|khẳng định|chia sẻ|cho rằng|nói rằng|phát biểu|theo lời|tuyên bố)\b)',
    re.IGNORECASE
)

RE_LACK_OF_CONTEXT = re.compile(
    r'^(Theo đó|Trước đó|Tuy nhiên|Ngoài ra|Bên cạnh đó|Đồng thời|Mặt khác|Cụ thể|Đáng chú ý|Được biết|Ông |Bà |Tại đây|Sau đó|Vì vậy)',
    re.IGNORECASE
)

RE_BOILERPLATE = re.compile(
    r'(Tuổi Trẻ Sao|Ý kiến bạn đọc|Bình luận của bạn|VnExpress trân trọng|Cài đặt ứng dụng|Xem thêm:|Đọc thêm:)',
    re.IGNORECASE
)


def split_sentences_vi(text: str) -> List[str]:
    """
    Splits Vietnamese text into clean, standalone sentences using regex,
    preserving numbers, abbreviations, and sentence terminators.
    """
    if not text:
        return []

    # Temporary mask abbreviations and decimals to prevent splitting on dots
    text_masked = RE_DECIMAL_NUMBER.sub(lambda m: m.group(0).replace('.', '<DOT>'), text)
    text_masked = RE_ABBREVIATIONS.sub(lambda m: m.group(0).replace('.', '<DOT>'), text_masked)

    # Split by sentence enders: . ? ! … \n
    raw_sentences = re.split(r'(?<=[.?!…])\s+|\n+', text_masked)

    cleaned: List[str] = []
    seen = set()
    for s in raw_sentences:
        s_unmasked = s.replace('<DOT>', '.').strip()
        # Clean extra whitespace
        s_unmasked = re.sub(r'\s+', ' ', s_unmasked)
        # Drop trivial noise sentences, duplicates, and boilerplate footer ads
        normalized = s_unmasked.lower()
        if len(s_unmasked) >= 20 and normalized not in seen and not RE_BOILERPLATE.search(s_unmasked):
            seen.add(normalized)
            cleaned.append(s_unmasked)

    return cleaned


def tokenize_syllables(sentence: str) -> List[str]:
    """
    Tokenizes sentence into lowercase syllables/words, removing punctuation and stopwords.
    """
    words = re.findall(r'\b[a-zA-ZÀ-ỹ0-9_]+\b', sentence.lower())
    return [w for w in words if w not in VI_STOPWORDS and not w.isdigit()]


def sentence_similarity(words1: List[str], words2: List[str]) -> float:
    """
    Calculates normalized word-overlap similarity between two sentences.
    """
    if not words1 or not words2:
        return 0.0
    common = set(words1) & set(words2)
    if not common:
        return 0.0
    # Log-smoothed overlap length
    return len(common) / (math.log(len(words1) + 1) + math.log(len(words2) + 1))


def extract_takeaways_and_highlights(
    text: str,
    max_takeaways: int = 3,
    max_total_sentences: int = 8,
    max_ratio: float = 0.25
) -> Tuple[List[str], List[Dict[str, Optional[str]]]]:
    """
    Applies TextRank + heuristics to extract takeaways and typed highlights.
    Returns: (takeaways, highlights)
    """
    sentences = split_sentences_vi(text)
    total_n = len(sentences)
    if total_n == 0:
        return [], []

    # Cap total returned sentences: max 8 and max 25% of article (min 3)
    allowed_total = max(3, min(max_total_sentences, int(math.ceil(total_n * max_ratio))))

    if total_n <= 3:
        # Very short article: return all as takeaways
        takeaways = sentences[:total_n]
        highlights = [
            {"text": s, "text_original": None, "type": "lead" if i == 0 else "general"}
            for i, s in enumerate(sentences)
        ]
        return takeaways, highlights

    # 1. Build TextRank graph
    tokenized = [tokenize_syllables(s) for s in sentences]
    graph = nx.Graph()
    for i in range(total_n):
        graph.add_node(i)

    for i in range(total_n):
        for j in range(i + 1, total_n):
            sim = sentence_similarity(tokenized[i], tokenized[j])
            if sim > 0.05:
                graph.add_edge(i, j, weight=sim)

    try:
        pagerank_scores = nx.pagerank(graph, weight="weight", max_iter=200)
    except Exception:
        pagerank_scores = {i: 1.0 / total_n for i in range(total_n)}

    # Normalize pagerank scores to 0.0 - 1.0
    max_pr = max(pagerank_scores.values()) if pagerank_scores else 1.0
    norm_scores = {i: pagerank_scores[i] / (max_pr or 1.0) for i in range(total_n)}

    # 2. Heuristics & Type assignment
    sentence_meta: List[Dict] = []
    for i, s in enumerate(sentences):
        score = norm_scores.get(i, 0.0)
        stype = "general"

        # Check lead
        is_lead = i < 2
        if is_lead:
            stype = "lead"
            score += 0.40

        # Check metric
        is_metric = bool(RE_METRIC.search(s))
        if is_metric and not is_lead:
            stype = "metric"
            score += 0.30

        # Check quote
        is_quote = bool(RE_QUOTE.search(s))
        if is_quote and not is_lead and not is_metric:
            stype = "quote"
            score += 0.25

        # Length penalty
        s_len = len(s)
        if s_len < 40:
            score -= 0.30
        elif s_len > 220:
            score -= 0.25

        # Takeaway context penalty (e.g. "Theo đó...")
        has_context_issue = bool(RE_LACK_OF_CONTEXT.search(s))
        takeaway_score = score - (0.50 if has_context_issue else 0.0)

        sentence_meta.append({
            "index": i,
            "text": s,
            "type": stype,
            "score": score,
            "takeaway_score": takeaway_score,
            "is_lead": is_lead
        })

    # 3. Select Takeaways (Plan: 1st is always sapo/lead, next 2 are top takeaway_score)
    takeaway_indices = [0]  # First sentence (sapo)
    remaining_candidates = [
        item for item in sentence_meta if item["index"] != 0 and len(item["text"]) >= 40
    ]
    remaining_candidates.sort(key=lambda x: x["takeaway_score"], reverse=True)

    for item in remaining_candidates:
        if len(takeaway_indices) >= max_takeaways:
            break
        takeaway_indices.append(item["index"])

    takeaways = [sentences[idx] for idx in takeaway_indices]

    # 4. Select Highlights
    # Pick top scored sentences up to allowed_total
    all_sorted_by_score = sorted(sentence_meta, key=lambda x: x["score"], reverse=True)
    selected_highlight_indices = set(takeaway_indices)

    for item in all_sorted_by_score:
        if len(selected_highlight_indices) >= allowed_total:
            break
        selected_highlight_indices.add(item["index"])

    # Sort highlights in original reading order
    ordered_indices = sorted(selected_highlight_indices)
    highlights = [
        {
            "text": sentences[idx],
            "text_original": None,
            "type": sentence_meta[idx]["type"]
        }
        for idx in ordered_indices
    ]

    return takeaways, highlights
