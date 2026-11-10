import math
from typing import List, Dict, Tuple, Optional
import regex as re
import networkx as nx

# Stopwords for Vietnamese syllable-level filtering
VI_STOPWORDS = {
    "và", "là", "của", "các", "những", "có", "trong", "được", "với", "cho",
    "về", "khi", "ở", "từ", "đã", "sẽ", "đang", "đến", "ra", "lại", "theo",
    "này", "đó", "thì", "mà", "như", "để", "do", "bởi", "bị", "hay", "hoặc",
    "nhưng", "cũng", "thế", "vì", "nếu", "nên", "vào", "cùng", "qua", "lên",
    "người", "việc", "ngày", "năm", "tháng", "rất", "nhiều", "quá", "ít", "hơn",
    "hết", "cả", "chỉ", "mới", "vừa", "tại", "nơi", "đây", "kia"
}

# Regex patterns
RE_ABBREVIATIONS = re.compile(
    r'\b(TP|ThS|TS|GS|PGS|BS|HĐND|UBND|VND|USD|NXB|TT|BT|TAND|VKSND|BQP|BCA|BTC|tr)\.',
    re.IGNORECASE
)
RE_INITIALS = re.compile(r'\b(\p{Lu})\.')  # e.g., L.V.H. or Nguyễn Văn A.
RE_DECIMAL_NUMBER = re.compile(r'\b\d+([.,]\d+)+\b')

# Location stamp at beginning of VnExpress sapo: e.g., "Quảng NgãiTàu..." -> "Quảng Ngãi - Tàu..."
RE_LOCATION_STAMP = re.compile(r'^(\p{Lu}[\p{L}\s]{0,25}?\p{Ll})(\p{Lu}\p{Ll})')

# Terminal punctuation: sentence MUST end in ., ?, !, or … (optionally followed by quote or bracket)
RE_VALID_END = re.compile(r'[.?!…]["”\')]*$')

# Precise metric regex: Requires word boundaries for short units like 'm', 'km', 'ha', 'kg'
RE_METRIC = re.compile(
    r'\b\d+([.,]\d+)?\s*(%|phần trăm|đồng|USD|EUR|tỷ|triệu|nghìn|vạn|km\b|m\b|ha\b|m2\b|kg\b|tấn\b|lít\b|kwh\b)',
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

RE_PHOTO_CAPTION = re.compile(
    r'(\s*[-–—]\s*(Ảnh|Nguồn|Đồ họa|Video):\s*[\p{L}\s.,]+$)|'
    r'(^(Ảnh|Nguồn|Đồ họa|Video):\s*[\p{L}\s.,]+$)',
    re.IGNORECASE
)


def clean_sentence(text: str) -> str:
    """Strips photo credits, cleans glued location stamps, and normalizes spacing."""
    text = RE_PHOTO_CAPTION.sub('', text).strip()
    text = RE_LOCATION_STAMP.sub(r'\1 - \2', text, count=1)
    return re.sub(r'\s+', ' ', text).strip()


def split_sentences_vi(text: str, title: Optional[str] = None) -> List[str]:
    """
    Splits Vietnamese text into clean sentences.
    Ensures:
    - Initials (L.V.H.) and decimals are preserved.
    - Quotes are balanced (does not split sentences midway through an open quote).
    - Sentences must end with a valid terminal mark (drops subheadings, captions, colon clauses).
    - Title sentences and boilerplate are dropped.
    """
    if not text:
        return []

    # 1. Mask abbreviations, initials (L.V.H.), and decimals
    text_masked = RE_DECIMAL_NUMBER.sub(lambda m: m.group(0).replace('.', '<DOT>'), text)
    text_masked = RE_ABBREVIATIONS.sub(lambda m: m.group(0).replace('.', '<DOT>'), text_masked)
    text_masked = RE_INITIALS.sub(r'\1<DOT>', text_masked)

    # 2. Raw split on sentence terminators
    raw_pieces = re.split(r'(?<=[.?!…])\s+|\n+', text_masked)

    # 3. Balance quotes: merge parts until quotation marks are balanced
    quote_balanced_pieces: List[str] = []
    buffer = ""
    for piece in raw_pieces:
        p_clean = piece.strip()
        if not p_clean:
            continue
        if buffer:
            buffer += " " + p_clean
        else:
            buffer = p_clean

        quotes_count = buffer.count('"') + buffer.count('“') + buffer.count('”')
        if quotes_count % 2 == 0:
            quote_balanced_pieces.append(buffer)
            buffer = ""
    if buffer:
        quote_balanced_pieces.append(buffer)

    cleaned: List[str] = []
    seen = set()
    norm_title = re.sub(r'[^\w\s]', '', title.lower()).strip() if title else ""

    for s in quote_balanced_pieces:
        s_unmasked = s.replace('<DOT>', '.').strip()
        s_cleaned = clean_sentence(s_unmasked)

        # Must have valid terminal punctuation (filters subheadings, captions without dots, colon clauses)
        if not RE_VALID_END.search(s_cleaned):
            continue

        if len(s_cleaned) < 25:
            continue

        norm_s = re.sub(r'[^\w\s]', '', s_cleaned.lower()).strip()
        if not norm_s or norm_s in seen:
            continue

        # Drop sentence if it is the article title
        if norm_title and (norm_s == norm_title or norm_s.startswith(norm_title) or norm_title.startswith(norm_s)):
            continue

        if RE_BOILERPLATE.search(s_cleaned):
            continue

        seen.add(norm_s)
        cleaned.append(s_cleaned)

    return cleaned


def tokenize_syllables(sentence: str) -> List[str]:
    """Tokenizes sentence into lowercase syllables, excluding stopwords and standalone digits."""
    words = re.findall(r'\b[\p{L}\p{N}_]+\b', sentence.lower())
    return [w for w in words if w not in VI_STOPWORDS and not w.isdigit()]


def sentence_similarity(words1: List[str], words2: List[str]) -> float:
    """Calculates normalized word-overlap similarity."""
    if not words1 or not words2:
        return 0.0
    common = set(words1) & set(words2)
    if not common:
        return 0.0
    return len(common) / (math.log(len(words1) + 1) + math.log(len(words2) + 1))


def extract_takeaways_and_highlights(
    text: str,
    title: Optional[str] = None,
    max_takeaways: int = 3,
    max_total_sentences: int = 8,
    max_ratio: float = 0.25
) -> Tuple[List[str], List[Dict[str, Optional[str]]]]:
    """
    Extracts takeaways and non-overlapping highlights.
    Strictly adheres to:
    - Ceiling: floor(total_n * 0.25), NEVER exceeds 25%.
    - Lead takeaway: 1st valid sentence without context transition ("Tuy nhiên", "Trước đó"...).
    - Highlights: NEXT top sentences (strictly disjoint from takeaways).
    """
    sentences = split_sentences_vi(text, title=title)
    total_n = len(sentences)

    # Strictly floor: total sentences shown <= 25% of article
    allowed_total = min(max_total_sentences, int(math.floor(total_n * max_ratio)))

    # If article has fewer than 4 sentences, 25% ceiling allows 0 sentences
    if allowed_total < 1 or total_n < 4:
        return [], []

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

        # Length penalties
        s_len = len(s)
        if s_len < 40:
            score -= 0.30
        elif s_len > 220:
            score -= 0.25

        # Context penalty for takeaways
        has_context_issue = bool(RE_LACK_OF_CONTEXT.search(s))
        takeaway_score = score - (0.50 if has_context_issue else 0.0)

        sentence_meta.append({
            "index": i,
            "text": s,
            "type": stype,
            "score": score,
            "takeaway_score": takeaway_score,
            "has_context_issue": has_context_issue,
            "is_lead": is_lead
        })

    # 3. Select Lead Takeaway:
    # First sentence among top 3 that does NOT have context issues ("Tuy nhiên", "Trước đó"...)
    lead_idx = 0
    for idx in range(min(3, total_n)):
        if not sentence_meta[idx]["has_context_issue"]:
            lead_idx = idx
            break

    takeaway_indices = [lead_idx]
    num_takeaways = min(max_takeaways, allowed_total)

    remaining_candidates = [
        item for item in sentence_meta if item["index"] != lead_idx and len(item["text"]) >= 40
    ]
    remaining_candidates.sort(key=lambda x: x["takeaway_score"], reverse=True)

    for item in remaining_candidates:
        if len(takeaway_indices) >= num_takeaways:
            break
        takeaway_indices.append(item["index"])

    takeaways = [sentences[idx] for idx in takeaway_indices]

    # 4. Select Highlights (Next top sentences, strictly EXCLUDING takeaways)
    allowed_highlights_count = allowed_total - len(takeaway_indices)
    highlights = []

    if allowed_highlights_count > 0:
        highlight_candidates = [
            item for item in sentence_meta if item["index"] not in takeaway_indices
        ]
        highlight_candidates.sort(key=lambda x: x["score"], reverse=True)
        selected_items = highlight_candidates[:allowed_highlights_count]
        # Sort in natural reading order
        selected_items.sort(key=lambda x: x["index"])

        highlights = [
            {
                "text": item["text"],
                "text_original": None,
                "type": item["type"]
            }
            for item in selected_items
        ]

    return takeaways, highlights
