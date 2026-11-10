import re
from datetime import datetime, timezone, timedelta
from typing import List, Dict, Set, Tuple, Optional
from summarizer import VI_STOPWORDS

def parse_iso(dt_str: str) -> Optional[datetime]:
    if not dt_str:
        return None
    try:
        # Handles 2026-11-10T14:35:05Z or +00:00
        clean = dt_str.replace("Z", "+00:00")
        return datetime.fromisoformat(clean)
    except Exception:
        return None

def clean_words(text: str) -> List[str]:
    """Extracts non-stopword tokens of length > 1."""
    clean = re.sub(r'[^\w\s]', ' ', text.lower())
    return [w for w in clean.split() if w and w not in VI_STOPWORDS and len(w) > 1]

def extract_entities(text: str) -> Set[str]:
    """Extracts key entities such as numbers with units, scores, and capitalized phrases."""
    ents = set()
    if not text:
        return ents
        
    # Scores and numbers with units
    nums = re.findall(r'\b\d+(?:[.,\-]\d+)*(?:\s*(?:tỷ|triệu|nghìn|đồng|usd|kg|km|h|%))?\b', text, re.IGNORECASE)
    for n in nums:
        if len(n) > 1:
            ents.add(n.lower().strip())
            
    # Capitalized named entities (e.g. "Việt Nam", "Thái Lan", "Bách Hóa Xanh")
    caps = re.findall(r'\b[A-ZĐÀ-Ỹ][a-zđà-ỹ]+(?:\s+[A-ZĐÀ-Ỹ][a-zđà-ỹ]+)+\b', text)
    for c in caps:
        ents.add(c.lower().strip())
        
    return ents

def is_duplicate_event(art1: Dict, art2: Dict) -> Tuple[bool, float]:
    """
    Evaluates whether two articles report the same event (Near-Duplicate Detection).
    Returns (is_duplicate, score).
    """
    t1_words = set(clean_words(art1.get("title", "")))
    t2_words = set(clean_words(art2.get("title", "")))
    
    if not t1_words or not t2_words:
        return False, 0.0
        
    title_overlap = len(t1_words & t2_words) / min(len(t1_words), len(t2_words))
    
    c1_text = art1.get("title", "") + " " + " ".join(art1.get("takeaways", []))
    c2_text = art2.get("title", "") + " " + " ".join(art2.get("takeaways", []))
    
    c1_words = set(clean_words(c1_text))
    c2_words = set(clean_words(c2_text))
    content_jaccard = len(c1_words & c2_words) / len(c1_words | c2_words) if (c1_words | c2_words) else 0.0
    
    e1 = extract_entities(c1_text)
    e2 = extract_entities(c2_text)
    entity_overlap = len(e1 & e2) / min(len(e1), len(e2)) if (e1 and e2) else 0.0
    
    score = 0.50 * title_overlap + 0.30 * entity_overlap + 0.20 * content_jaccard
    
    is_dup = (
        title_overlap >= 0.60
        or (title_overlap >= 0.40 and (entity_overlap >= 0.35 or content_jaccard >= 0.18))
        or (entity_overlap >= 0.60 and content_jaccard >= 0.18)
    )
    
    return is_dup, score

def is_within_time_window(dt1_str: str, dt2_str: str, max_hours: int = 12) -> bool:
    """Checks if two ISO timestamps are within max_hours of each other."""
    dt1 = parse_iso(dt1_str)
    dt2 = parse_iso(dt2_str)
    if not dt1 or not dt2:
        return True # fallback if unparseable
    diff = abs((dt1 - dt2).total_seconds())
    return diff <= (max_hours * 3600)

def cluster_articles(
    new_articles: List[Dict],
    recent_articles: List[Dict],
    max_hours: int = 12
) -> List[Dict]:
    """
    Groups new articles into topic clusters within a 12-hour window (Phương án B: Google News style).
    Assigns 'cluster_id' to each article.
    """
    clustered_new: List[Dict] = []
    
    # Pre-index recent articles by category for fast matching
    recent_by_cat: Dict[str, List[Dict]] = {}
    for r in recent_articles:
        cat = r.get("category_id")
        if cat:
            recent_by_cat.setdefault(cat, []).append(r)
            
    for item in new_articles:
        assigned_cluster = None
        best_score = 0.0
        cat = item.get("category_id")
        pub_at = item.get("published_at", "")
        
        # 1. Match against recent articles from database (last 12 hours)
        candidates = recent_by_cat.get(cat, [])
        for cand in candidates:
            if is_within_time_window(pub_at, cand.get("published_at", ""), max_hours):
                is_dup, score = is_duplicate_event(item, cand)
                if is_dup and score > best_score:
                    best_score = score
                    assigned_cluster = cand.get("cluster_id") or cand.get("id")
                    
        # 2. Match against earlier articles in the CURRENT batch
        if not assigned_cluster:
            for prev in clustered_new:
                if prev.get("category_id") == cat and is_within_time_window(pub_at, prev.get("published_at", ""), max_hours):
                    is_dup, score = is_duplicate_event(item, prev)
                    if is_dup and score > best_score:
                        best_score = score
                        assigned_cluster = prev.get("cluster_id") or prev.get("id")
                        
        if assigned_cluster:
            item["cluster_id"] = assigned_cluster
            print(f"  [Cluster] Grouped '{item['title'][:40]}...' into cluster '{assigned_cluster}' (score: {best_score:.2f})")
        else:
            item["cluster_id"] = item["id"]
            
        clustered_new.append(item)
        
    return clustered_new
