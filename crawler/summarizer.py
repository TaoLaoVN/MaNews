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
# Abbreviations: strictly uppercase formal titles & institutions, followed by space and name/word.
# Explicitly excludes currency units (USD, VND) or common words (tr.) so sentence-ending periods are never swallowed.
RE_ABBREVIATIONS = re.compile(
    r'\b(TP|ThS|TS|GS|PGS|BS|HĐND|UBND|NXB|BT|TAND|VKSND|BQP|BCA|BTC)\.(?=\s+[\p{Lu}\p{Ll}])'
)

# Multi-letter person initials:
# 1. At sentence boundary (e.g. "N.V.A. Công an"): preserve final period for splitting
RE_MULTI_INITIALS_END = re.compile(r'\b((?:\p{Lu}\.\s*)+)(\p{Lu})\.(\s*)(?=\p{Lu}|$|\n)')
# 2. Mid-sentence multi-initials (e.g. "L.V.H. được điều trị"): mask all periods
RE_MULTI_INITIALS_MID = re.compile(r'\b(\p{Lu})\.(?:\s*\p{Lu}\.)+')

# Single initial in the middle of a sentence (e.g. "ông A. cho biết")
RE_SINGLE_INITIAL_MID = re.compile(r'\b(ông|bà|anh|chị|cháu|bé|người bệnh)\s+(\p{Lu})\.(\s+\p{Ll})', re.IGNORECASE)

RE_DECIMAL_NUMBER = re.compile(r'\b\d+([.,]\d+)+\b')

# Whitelist of known locations for fixing glued VnExpress location stamps.
# Excludes single-syllable names (Anh, Mỹ, Nga, Đức, Pháp, Huế) to prevent corrupting names like "Đức Phúc" or "Anh Tuấn".
KNOWN_LOCATIONS = {
    "Hà Nội", "TP HCM", "Hải Phòng", "Đà Nẵng", "Cần Thơ", "Quảng Ngãi", "Tây Ninh",
    "Bình Định", "Khánh Hòa", "Quảng Ninh", "Lâm Đồng", "Đồng Nai", "Bình Dương",
    "Nghệ An", "Thanh Hóa", "Bắc Ninh", "Bắc Giang", "Hải Dương", "Hưng Yên",
    "Thái Bình", "Nam Định", "Ninh Bình", "Hà Nam", "Vĩnh Phúc", "Phú Thọ",
    "Thái Nguyên", "Lạng Sơn", "Cao Bằng", "Bắc Kạn", "Tuyên Quang", "Hà Giang",
    "Lào Cai", "Yên Bái", "Điện Biên", "Lai Châu", "Sơn La", "Hòa Bình",
    "Hà Tĩnh", "Quảng Bình", "Quảng Trị", "Thừa Thiên Huế", "Quảng Nam",
    "Bình Thuận", "Ninh Thuận", "Phú Yên", "Kon Tum", "Gia Lai", "Đắk Lắk",
    "Đắk Nông", "Bình Phước", "Bà Rịa - Vũng Tàu", "Vũng Tàu", "Phú Quốc",
    "Long An", "Tiền Giang", "Bến Tre", "Trà Vinh", "Vĩnh Long", "Đồng Tháp",
    "An Giang", "Kiên Giang", "Hậu Giang", "Sóc Trăng", "Bạc Liêu", "Cà Mau",
    "Thượng Hải", "Bắc Kinh", "Washington", "New York", "Tokyo", "Seoul",
    "London", "Paris", "Berlin", "Moscow", "Moskva", "Bangkok", "Singapore",
    "Trung Quốc", "Nhật Bản", "Hàn Quốc", "Ukraine", "Israel", "Iran", "Gaza"
}
LOCATIONS_PATTERN = "|".join(re.escape(loc) for loc in sorted(KNOWN_LOCATIONS, key=len, reverse=True))
RE_LOCATION_GLUE = re.compile(rf'^({LOCATIONS_PATTERN})([A-ZĐÀ-Ỹ])')

# Terminal punctuation: sentence MUST end in ., ?, !, or … (optionally followed by quote or bracket)
RE_VALID_END = re.compile(r'[.?!…]["”\')]*$')

# Valid start: sentence MUST begin with an uppercase letter, digit, or camelCase brand (e.g. iPhone, eVTOL)
# (optionally preceded by opening quote/bracket). Drops uncapitalized fragments or list continuation clauses.
RE_VALID_START = re.compile(r'^[“"«\'‘\(\[]*([\p{Lu}\d]|[a-z]\p{Lu})')

# Inch unit: number followed by double quote (e.g. 6,7" or 55")
# Converted to typographic double prime (″) to prevent collision with quotation marks
RE_INCH_UNIT = re.compile(r'(\b\d+(?:[.,]\d+)?)"(?!\w)')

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


def is_quote_balanced(s: str) -> bool:
    """Checks whether double quotes and guillemets are properly paired."""
    double_quotes = s.count('"') + s.count('“') + s.count('”')
    guillemets = s.count('«') + s.count('»')
    return (double_quotes % 2 == 0) and (guillemets % 2 == 0)


def clean_sentence(text: str) -> str:
    """Strips photo credits, cleans glued whitelisted location stamps, leading bullet dashes, and normalizes spacing."""
    text = RE_PHOTO_CAPTION.sub('', text).strip()
    text = RE_LOCATION_GLUE.sub(r'\1 - \2', text)
    text = re.sub(r'^[-–—•*]\s*', '', text)
    return re.sub(r'\s+', ' ', text).strip()


def split_sentences_vi(text: str, title: Optional[str] = None) -> List[str]:
    """
    Splits Vietnamese text into clean sentences.
    - Operates paragraph by paragraph to prevent cross-paragraph quote bleeding.
    - Preserves multi-initials (L.V.H.) mid-sentence while splitting at sentence boundary (N.V.A. Công an).
    - Preserves single initials in mid-sentence while splitting correctly at sentence end.
    - Enforces balanced quotation marks to prevent half-cut quotes.
    - Requires valid uppercase/digit starting character (drops uncapitalized fragments).
    - Requires valid terminal punctuation (.?!…).
    - Drops article title and boilerplate.
    """
    if not text:
        return []

    # 0. Convert inch unit double quotes (e.g. 6,7") to double prime (″) to prevent quote unbalance
    text = RE_INCH_UNIT.sub(r'\1″', text)

    # 1. Mask decimals and abbreviations
    text_masked = RE_DECIMAL_NUMBER.sub(lambda m: m.group(0).replace('.', '<DOT>'), text)
    text_masked = RE_ABBREVIATIONS.sub(lambda m: m.group(0).replace('.', '<DOT>'), text_masked)

    # Mask multi-letter person initials
    def repl_multi_end(m):
        prefix = m.group(1).replace('.', '<DOT>')
        last_letter = m.group(2)
        space = m.group(3)
        return f'{prefix}{last_letter}.{space}'

    text_masked = RE_MULTI_INITIALS_END.sub(repl_multi_end, text_masked)
    text_masked = RE_MULTI_INITIALS_MID.sub(lambda m: m.group(0).replace('.', '<DOT>'), text_masked)
    text_masked = RE_SINGLE_INITIAL_MID.sub(lambda m: f"{m.group(1)} {m.group(2)}<DOT>{m.group(3)}", text_masked)

    # 2. Process paragraph by paragraph to isolate quote scope
    paragraphs = [p.strip() for p in text_masked.splitlines() if p.strip()]
    cleaned_pieces: List[str] = []

    for para in paragraphs:
        raw_pieces = re.split(r'(?<=[.?!…])\s+', para)
        buffer = ""
        for piece in raw_pieces:
            p_clean = piece.strip()
            if not p_clean:
                continue
            buffer = (buffer + " " + p_clean) if buffer else p_clean

            quotes_count = (
                buffer.count('"') + buffer.count('“') + buffer.count('”')
                + buffer.count('«') + buffer.count('»')
            )
            if quotes_count % 2 == 0:
                cleaned_pieces.append(buffer)
                buffer = ""

        # Flush buffer at paragraph end; never bleed quotes into subsequent paragraphs
        if buffer:
            cleaned_pieces.append(buffer)

    cleaned: List[str] = []
    seen = set()
    norm_title = re.sub(r'[^\w\s]', '', title.lower()).strip() if title else ""

    for s in cleaned_pieces:
        s_unmasked = s.replace('<DOT>', '.').strip()
        s_cleaned = clean_sentence(s_unmasked)

        # Must have valid terminal punctuation
        if not RE_VALID_END.search(s_cleaned):
            continue

        # Must start with uppercase letter, digit, or opening quote/bracket (rejects lowercase fragments)
        if not RE_VALID_START.search(s_cleaned):
            continue

        # Must have balanced quotation marks (rejects broken quote halves)
        if not is_quote_balanced(s_cleaned):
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


EN_STOPWORDS = {
    "the", "a", "an", "and", "or", "but", "of", "to", "in", "on", "at", "for", "with", "by",
    "from", "as", "is", "are", "was", "were", "be", "been", "it", "its", "that", "this",
    "these", "those", "has", "have", "had", "will", "would", "can", "could", "also", "not",
    "he", "she", "they", "we", "you", "i", "his", "her", "their", "our", "which", "who",
    "than", "so", "if", "about", "into", "more", "up", "out", "said"
}

RE_EN_ABBREVIATIONS = re.compile(
    r'\b(Mr|Mrs|Ms|Dr|Prof|Inc|Ltd|Corp|Co|St|Jr|Sr|vs|No|Sen|Rep|Gov|Gen|Lt|Col|Sgt|Mt)\.'
)
RE_EN_DOTTED_ACRONYM = re.compile(r'\b(?:\p{Lu}\.){2,}')

RE_EN_BOILERPLATE = re.compile(
    r'(Image Credits?|Sign up|Subscribe|Read more|Follow us|Newsletter|TechCrunch Disrupt|'
    r'Click here|All rights reserved|Related:|Watch:|Listen:)',
    re.IGNORECASE
)

RE_EN_METRIC = re.compile(
    r'(\$\s?\d[\d.,]*|\b\d+([.,]\d+)?\s*(%|percent|trillion|billion|million|thousand|users|employees|km|miles|kg)\b)',
    re.IGNORECASE
)

RE_EN_QUOTE = re.compile(
    r'([“"][^”"]{8,}[”"])|(\b(said|says|told|added|argued|claimed|announced|according to)\b)',
    re.IGNORECASE
)

RE_EN_LACK_OF_CONTEXT = re.compile(
    r'^(However|Meanwhile|Also|Additionally|Moreover|In addition|Previously|Earlier|He |She |They |It |This |That |These |Those )'
)


def split_sentences_en(text: str, title: Optional[str] = None, boilerplate=None) -> List[str]:
    """Splits English (or Russian, via [boilerplate]) text into clean sentences
    (balanced quotes, valid start/end, no boilerplate/title)."""
    boilerplate = boilerplate or RE_EN_BOILERPLATE
    if not text:
        return []

    masked = RE_DECIMAL_NUMBER.sub(lambda m: m.group(0).replace('.', '<DOT>'), text)
    masked = RE_EN_ABBREVIATIONS.sub(lambda m: m.group(0).replace('.', '<DOT>'), masked)
    masked = RE_EN_DOTTED_ACRONYM.sub(lambda m: m.group(0).replace('.', '<DOT>'), masked)

    cleaned_pieces: List[str] = []
    for para in [p.strip() for p in masked.splitlines() if p.strip()]:
        buffer = ""
        for piece in re.split(r'(?<=[.?!…]["”\')]?)\s+(?=["“\'(\[]?[\p{Lu}\d])', para):
            p_clean = piece.strip()
            if not p_clean:
                continue
            buffer = (buffer + " " + p_clean) if buffer else p_clean
            if (buffer.count('"') + buffer.count('“') + buffer.count('”')) % 2 == 0:
                cleaned_pieces.append(buffer)
                buffer = ""
        if buffer:
            cleaned_pieces.append(buffer)

    cleaned: List[str] = []
    seen = set()
    norm_title = re.sub(r'[^\w\s]', '', title.lower()).strip() if title else ""

    for s in cleaned_pieces:
        s_clean = re.sub(r'\s+', ' ', s.replace('<DOT>', '.')).strip()
        if not RE_VALID_END.search(s_clean) or not RE_VALID_START.search(s_clean):
            continue
        if not is_quote_balanced(s_clean) or len(s_clean) < 25:
            continue
        if boilerplate.search(s_clean):
            continue
        norm_s = re.sub(r'[^\w\s]', '', s_clean.lower()).strip()
        if not norm_s or norm_s in seen:
            continue
        if norm_title and (norm_s == norm_title or norm_s.startswith(norm_title) or norm_title.startswith(norm_s)):
            continue
        seen.add(norm_s)
        cleaned.append(s_clean)

    return cleaned


RU_STOPWORDS = {
    "и", "в", "во", "не", "что", "он", "на", "я", "с", "со", "как", "а", "то", "все", "она",
    "так", "его", "но", "да", "ты", "к", "у", "же", "вы", "за", "бы", "по", "только", "ее",
    "мне", "было", "вот", "от", "меня", "еще", "нет", "о", "из", "ему", "теперь", "когда",
    "даже", "ну", "вдруг", "ли", "если", "уже", "или", "ни", "быть", "был", "него", "до",
    "вас", "нибудь", "опять", "уж", "вам", "ведь", "там", "потом", "себя", "ничего", "ей",
    "может", "они", "тут", "где", "есть", "надо", "ней", "для", "мы", "тебя", "их", "чем",
    "была", "сам", "чтоб", "без", "будто", "чего", "раз", "тоже", "себе", "под", "будет",
    "это", "этот", "эта", "эти", "также", "который", "которая", "которые", "при", "об",
    "после", "между", "перед", "через", "над", "более", "очень", "были", "были", "своей",
}

RU_BOILERPLATE = re.compile(
    r'(Подписывайтесь|Читайте также|Читайте нас|Подпишитесь|Фото:|Источник:|Все права защищены|'
    r'Meduza|Lenta\.ru|Смотрите также|Присоединяйтесь)',
    re.IGNORECASE
)

RU_METRIC = re.compile(
    r'(\b\d+([.,]\d+)?\s*(%|процент\w*|руб\w*|долл\w*|евро|млн|млрд|трлн|тыс\w*|км|кг|тонн\w*)(?!\w))',
    re.IGNORECASE
)

RU_QUOTE = re.compile(
    r'([«“"][^»”"]{8,}[»”"])|(\b(заявил\w*|сообщил\w*|отметил\w*|подчеркнул\w*|рассказал\w*|по словам|по данным)\b)',
    re.IGNORECASE
)

RU_LACK_OF_CONTEXT = re.compile(
    r'^(Однако|При этом|Также|Кроме того|Ранее|Тем временем|Он |Она |Они |Это |Эти |Тот |Та )'
)


def tokenize_syllables(sentence: str, lang: str = "vi") -> List[str]:
    """Tokenizes sentence into lowercase words, excluding stopwords and standalone digits."""
    stop = EN_STOPWORDS if lang == "en" else RU_STOPWORDS if lang == "ru" else VI_STOPWORDS
    words = re.findall(r'\b[\p{L}\p{N}_]+\b', sentence.lower())
    return [w for w in words if w not in stop and not w.isdigit()]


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
    max_ratio: float = 0.25,
    lang: str = "vi"
) -> Tuple[List[str], List[Dict[str, Optional[str]]]]:
    """
    Extracts takeaways and non-overlapping highlights.
    - Ceiling: math.floor(total_n * 0.25), strictly <= 25%.
    - Lead takeaway: 1st valid sentence without context transition ("Tuy nhiên", "Trước đó"...).
    - Highlights: NEXT top sentences (strictly disjoint from takeaways).
    """
    if lang == "ru":
        sentences = split_sentences_en(text, title=title, boilerplate=RU_BOILERPLATE)
        re_metric, re_quote, re_context = RU_METRIC, RU_QUOTE, RU_LACK_OF_CONTEXT
    elif lang == "en":
        sentences = split_sentences_en(text, title=title)
        re_metric, re_quote, re_context = RE_EN_METRIC, RE_EN_QUOTE, RE_EN_LACK_OF_CONTEXT
    else:
        sentences = split_sentences_vi(text, title=title)
        re_metric, re_quote, re_context = RE_METRIC, RE_QUOTE, RE_LACK_OF_CONTEXT
    total_n = len(sentences)

    # Strictly floor: total sentences shown <= 25% of article
    allowed_total = min(max_total_sentences, int(math.floor(total_n * max_ratio)))

    # If article has fewer than 4 sentences, 25% ceiling allows 0 sentences
    if allowed_total < 1 or total_n < 4:
        return [], []

    # 1. Build TextRank graph
    tokenized = [tokenize_syllables(s, lang) for s in sentences]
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
        is_metric = bool(re_metric.search(s))
        if is_metric and not is_lead:
            stype = "metric"
            score += 0.30

        # Check quote
        is_quote = bool(re_quote.search(s))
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
        has_context_issue = bool(re_context.search(s))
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


# ---------------------------------------------------------
# Sentiment & Impact Analysis (Rule-based & Keywords)
# ---------------------------------------------------------

VI_POSITIVE_KEYWORDS = {
    "tăng trưởng", "khởi sắc", "thành công", "đột phá", "phục hồi", "thuận lợi",
    "tích cực", "kỷ lục", "phát triển", "hợp tác", "hạ nhiệt", "thắng lớn", "khen ngợi",
    "giải cứu", "an toàn", "ổn định", "mở rộng", "nâng cấp", "tăng vọt", "lãi ròng",
    "dẫn đầu", "xuất sắc", "thăng hạng", "triển vọng", "bước tiến", "vinh danh",
    "bội thu", "lạc quan", "hồi phục", "lợi nhuận"
}

VI_NEGATIVE_KEYWORDS = {
    "tai nạn", "tử vong", "thiệt hại", "sụt giảm", "thua lỗ", "bắt giữ", "khởi tố",
    "cháy", "lũ lụt", "sạt lở", "dịch bệnh", "khủng hoảng", "đình trệ", "căng thẳng",
    "vi phạm", "cảnh báo", "sụp đổ", "tranh chấp", "tử nạn", "chìm tàu", "thảm kịch",
    "suy thoái", "nợ xấu", "truy tố", "điều tra", "phá sản", "phong tỏa", "lừa đảo",
    "tấn công", "leo thang", "trừng phạt", "ô nhiễm", "đình chỉ", "mất mát"
}

VI_HIGH_IMPACT = {
    "chính phủ", "thủ tướng", "quốc hội", "trung ương", "bộ chính trị", "tổng bí thư",
    "chủ tịch nước", "nghị định", "luật", "thông tư", "ngân hàng nhà nước", "lãi suất",
    "toàn quốc", "khẩn cấp", "chiến tranh", "xung đột", "đại dịch", "chấn động",
    "nghìn tỷ", "tỷ usd", "triệu người", "bão số", "vỡ đập", "động đất", "tổng tuyển cử"
}

VI_MEDIUM_IMPACT = {
    "ubnd", "sở giao thông", "sở giáo dục", "thị trường", "chuyên gia", "dự báo",
    "điều chỉnh", "kế hoạch", "xu hướng", "doanh nghiệp", "đề xuất", "quy hoạch",
    "khởi công", "xuất khẩu", "nhập khẩu", "giá xăng", "tỷ giá", "bộ y tế", "bộ công an"
}

EN_POSITIVE_KEYWORDS = {
    "growth", "surge", "gain", "profit", "success", "breakthrough", "rally", "boost",
    "boom", "record", "recovery", "outperform", "soar", "advance", "milestone", "optimism"
}

EN_NEGATIVE_KEYWORDS = {
    "drop", "fall", "crash", "loss", "plunge", "decline", "slump", "crisis", "war",
    "strike", "attack", "death", "fatal", "kill", "investigation", "probe", "arrest",
    "fraud", "recession", "sanction", "deficit", "tension", "collapse"
}

EN_HIGH_IMPACT = {
    "white house", "congress", "parliament", "president", "federal reserve", "fed",
    "interest rate", "nationwide", "state of emergency", "war", "conflict", "central bank",
    "billion", "trillion", "treaty", "supreme court", "nuclear"
}


def analyze_sentiment_and_impact(
    text: str,
    title: str = "",
    takeaways: Optional[List[str]] = None,
    lang: str = "vi"
) -> Tuple[str, str]:
    """
    Analyzes sentiment ('positive' | 'negative' | 'neutral')
    and impact level ('high' | 'medium' | 'low') based on key article text.
    Title and takeaways carry higher weight than raw body text.
    """
    t_lower = (title or "").lower()
    takeaway_text = " ".join(takeaways or []).lower()
    sample_text = f"{t_lower} {takeaway_text} {(text or '')[:800].lower()}"

    if lang in ("en", "ru"):
        pos_kw = EN_POSITIVE_KEYWORDS
        neg_kw = EN_NEGATIVE_KEYWORDS
        high_imp = EN_HIGH_IMPACT
    else:
        pos_kw = VI_POSITIVE_KEYWORDS
        neg_kw = VI_NEGATIVE_KEYWORDS
        high_imp = VI_HIGH_IMPACT

    pos_score = 0
    neg_score = 0

    # Title occurrences count for 2 points, takeaway/body 1 point
    for w in pos_kw:
        if w in t_lower:
            pos_score += 2
        elif w in sample_text:
            pos_score += 1

    for w in neg_kw:
        if w in t_lower:
            neg_score += 2
        elif w in sample_text:
            neg_score += 1

    if pos_score > neg_score and (pos_score - neg_score) >= 2:
        sentiment = "positive"
    elif neg_score > pos_score and (neg_score - pos_score) >= 2:
        sentiment = "negative"
    else:
        sentiment = "neutral"

    # Impact assessment
    high_count = sum(1 for w in high_imp if w in sample_text)
    if high_count >= 2 or any(w in t_lower for w in high_imp):
        impact = "high"
    elif lang == "vi" and any(w in sample_text for w in VI_MEDIUM_IMPACT):
        impact = "medium"
    elif high_count == 1:
        impact = "medium"
    else:
        impact = "low"

    return sentiment, impact

