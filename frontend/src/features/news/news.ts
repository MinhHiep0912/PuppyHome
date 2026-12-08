export type NewsCategory = "QUEST" | "EVENT" | "LOCATION";
export type NewsStatus = "PUBLISHED" | "UNPUBLISHED";

export interface NewsPage<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface NewsListItem {
  id: number;
  title: string;
  slug: string;
  category: NewsCategory;
  summary: string | null;
  coverImageUrl: string | null;
  externalLink: string | null;
  publishedAt: string | null;
}

export interface NewsDetail extends NewsListItem {
  content: string;
  createdAt: string;
  updatedAt: string;
}

export interface AdminNewsListItem extends NewsListItem {
  status: NewsStatus;
  authorId: number;
  updatedBy: number | null;
  createdAt: string;
  updatedAt: string;
}

export interface AdminNews extends AdminNewsListItem {
  content: string;
}

export interface NewsCreateInput {
  title: string;
  slug?: string;
  category: NewsCategory;
  summary?: string | null;
  content: string;
  coverImageUrl?: string | null;
  externalLink?: string | null;
  status: NewsStatus;
}

export interface NewsUpdateInput {
  title: string;
  slug?: string;
  category: NewsCategory;
  summary?: string | null;
  content?: string;
  coverImageUrl?: string | null;
  externalLink?: string | null;
  status: NewsStatus;
}
