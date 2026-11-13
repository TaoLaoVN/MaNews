/**
 * "Bài liên quan" for the article detail screen: other recent stories about the same topic (matched on title
 * words), found across all categories. Titles are Vietnamese (domestic, or translated foreign), so matching is
 * on syllables: shared adjacent syllable pairs ("u23 việt", "đàm phán") weigh more than single shared words.
 * If too few topic matches exist, the list is topped up with the newest stories of the same category.
 */

export interface RelCandidate {
  id: string;
  source_id: string;
  source_name: string;
  title: string;
  thumbnail: string | null;
  published_at: string;
  lang: string;
  category_id: string;
  /** Set when `title` is a Vietnamese translation of a foreign title. */
  title_original?: string | null;
}

/** The article being viewed. */
export interface RelBase {
  title: string;
  category: string;
  lang: string;
  title_original?: string | null;
}

export interface RelatedArticle {
  id: string;
  source_id: string;
  source_name: string;
  title: string;
  thumbnail: string | null;
  published_at: string;
  lang: string;
  category: string;
  /** "topic": shares words with the open article; "category": just a recent story of the same category. */
  match: 'topic' | 'category';
}

const STOPWORDS = new Set([
  'và', 'của', 'là', 'có', 'được', 'cho', 'trong', 'với', 'các', 'những', 'một', 'này', 'khi', 'từ', 'đã', 'sẽ',
  'không', 'để', 'tại', 'về', 'như', 'bị', 'ra', 'vào', 'lên', 'hơn', 'nhiều', 'còn', 'cũng', 'đến', 'sau',
  'trước', 'nên', 'thì', 'mà', 'nhưng', 'theo', 'người', 'ông', 'bà', 'nói', 'sao', 'gì', 'vì', 'đang', 'rất',
  'the', 'and', 'of', 'to', 'in', 'is', 'for', 'on', 'at', 'by', 'with',
]);

const MIN_TOPIC_SCORE = 4;   // e.g. one distinctive syllable pair plus one word, or four shared words
const MIN_TOTAL = 3;         // top up with same-category stories until the list has this many
const BIGRAM_WEIGHT = 3;

// Words and pairs that appear in headlines of every topic: they join a pair but never score on their own
// (otherwise "Việt Nam" or "đầu tiên" would relate unrelated stories).
const GENERIC_WORDS = new Set([
  'việt', 'nam', 'năm', 'ngày', 'tháng', 'hôm', 'nay', 'mới', 'nhất', 'đầu', 'tiên', 'tiếp', 'tục', 'lớn',
  'nhiều', 'thêm', 'hơn', 'vụ', 'cùng', 'làm', 'đưa', 'chỉ', 'đạo', 'nhà', 'nước', 'thành', 'phố',
]);
const GENERIC_PAIRS = new Set([
  'việt nam', 'đầu tiên', 'tiếp tục', 'hôm nay', 'chỉ đạo', 'nhà nước', 'thành phố', 'thế giới',
]);

/** Lowercased significant tokens in order (stopwords and bare years become null so pairs never span them). */
function tokens(title: string): (string | null)[] {
  const words = title
    .normalize('NFC')
    .toLowerCase()
    .replace(/[^\p{L}\p{N}]+/gu, ' ')
    .split(' ')
    .filter(Boolean);
  return words.map((w) => {
    if (w.length < 2 || STOPWORDS.has(w)) return null;
    if (/^(19|20)\d\d$/.test(w)) return null; // years match everything
    if (/^\d{1,2}$/.test(w)) return null;      // day/month numbers ("13.11") match everything
    return w;
  });
}

function features(title: string): { words: Set<string>; pairs: Set<string> } {
  const t = tokens(title);
  const words = new Set<string>();
  const pairs = new Set<string>();
  for (let i = 0; i < t.length; i++) {
    const w = t[i];
    if (!w) continue;
    words.add(w);
    const next = t[i + 1];
    if (next) pairs.add(`${w} ${next}`);
  }
  return { words, pairs };
}

/** A title is Vietnamese text when the article is Vietnamese, or a foreign one that has been translated. */
function hasVietnameseTitle(a: { lang: string; title_original?: string | null }): boolean {
  return a.lang === 'vi' || !!a.title_original;
}

export function rankRelated(
  article: RelBase,
  candidates: RelCandidate[],
  limit = 5
): RelatedArticle[] {
  const { title, category } = article;
  const base = features(title);
  // Matching works on Vietnamese syllables only: an untranslated foreign title (Russian, English) is never
  // compared by words, it just gets the same-category fallback among articles of its own language.
  const topicMatching = hasVietnameseTitle(article);
  const toDto = (c: RelCandidate, match: 'topic' | 'category'): RelatedArticle => ({
    id: c.id,
    source_id: c.source_id,
    source_name: c.source_name,
    title: c.title,
    thumbnail: c.thumbnail,
    published_at: c.published_at,
    lang: c.lang,
    category: c.category_id,
    match,
  });

  const scored: { c: RelCandidate; score: number }[] = [];
  for (const c of candidates) {
    if (!topicMatching || !hasVietnameseTitle(c)) continue;
    const f = features(c.title);
    let score = 0;
    for (const p of f.pairs) if (base.pairs.has(p) && !GENERIC_PAIRS.has(p)) score += BIGRAM_WEIGHT;
    for (const w of f.words) if (base.words.has(w) && !GENERIC_WORDS.has(w)) score += 1;
    if (score >= MIN_TOPIC_SCORE) scored.push({ c, score });
  }
  scored.sort((a, b) => b.score - a.score || (a.c.published_at < b.c.published_at ? 1 : -1));

  const result: RelatedArticle[] = scored.slice(0, limit).map((s) => toDto(s.c, 'topic'));
  if (result.length < MIN_TOTAL) {
    const used = new Set(result.map((r) => r.id));
    const recent = candidates
      .filter((c) => c.category_id === category && !used.has(c.id) && (topicMatching || c.lang === article.lang))
      .sort((a, b) => (a.published_at < b.published_at ? 1 : -1));
    for (const c of recent) {
      if (result.length >= MIN_TOTAL) break;
      result.push(toDto(c, 'category'));
    }
  }
  return result;
}
