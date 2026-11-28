export type HighlightType = 'lead' | 'quote' | 'metric' | 'general';
export type SentimentType = 'positive' | 'negative' | 'neutral';
export type ImpactType = 'high' | 'medium' | 'low';

export interface HighlightItem {
  text: string;
  text_original?: string | null;
  type: HighlightType;
}

export interface IngestArticle {
  id: string;
  url: string;
  source_id: string;
  category_id: string;
  title: string;
  title_original?: string | null;
  thumbnail?: string | null;
  lang: string;
  published_at: string;
  takeaways: string[];
  /** English originals of `takeaways` when `takeaways` holds a Vietnamese (Gemini) translation. */
  takeaways_original?: string[] | null;
  cluster_id?: string | null;
  sentiment?: SentimentType | null;
  impact?: ImpactType | null;
  highlights: HighlightItem[];
}

export interface IngestRequest {
  articles: IngestArticle[];
}

export interface CheckUrlsRequest {
  urls: string[];
}

export interface CheckUrlsResponse {
  existing_urls: string[];
}

export interface RelatedSourceDTO {
  id: string;
  source_id: string;
  source_name: string;
  title: string;
  url: string;
  published_at?: string;
}

export interface RelatedArticleDTO {
  id: string;
  source_id: string;
  source_name: string;
  title: string;
  thumbnail: string | null;
  published_at: string;
  lang: string;
  category: string;
  /** "topic": shares words with the open article; "category": newest story of the same category. */
  match: 'topic' | 'category';
}

export interface ArticleDTO {
  id: string;
  url: string;
  title: string;
  title_original: string | null;
  source: string;
  source_id: string;
  category: string;
  lang: string;
  thumbnail: string | null;
  published_at: string;
  takeaways: string[];
  takeaways_original: string[];
  cluster_id?: string | null;
  sentiment?: SentimentType | null;
  impact?: ImpactType | null;
  related_sources?: RelatedSourceDTO[];
  related_articles?: RelatedArticleDTO[];
  highlights?: HighlightItem[];
}

export interface FeedResponse {
  articles: ArticleDTO[];
  next_cursor: string | null;
  active_sources: string[];
  /** Ids hidden or deleted within the retention window (first page only): the app removes them from its cache. */
  removed_ids?: string[];
}

export interface Env {
  DB: D1Database;
  INGEST_KEY: string;
  /** Days an article is kept before the nightly purge deletes it (default 7). */
  RETENTION_DAYS?: string;
  /** Telegram admin bot: shared secret Telegram echoes in a header (set with `wrangler secret put`). */
  TELEGRAM_WEBHOOK_SECRET?: string;
  /** Telegram admin bot: the only chat id whose commands are obeyed (and who receives reports and alerts). */
  TELEGRAM_ADMIN_CHAT_ID?: string;
  /** Telegram bot token, only used to SEND the morning report and alerts (commands are answered without it). */
  TELEGRAM_BOT_TOKEN?: string;
  /** Test only: replaces https://api.telegram.org so the e2e test can use a fake server. */
  TELEGRAM_API_BASE?: string;
}
