export interface Page<T> {
  total: number
  limit: number
  offset: number
  items: T[]
}

export interface MapperRow {
  osu_user_id: number
  username: string
  country_code: string | null
  avatar_url: string | null
  follower_count: number
  ranked_sets: number
  guest_diffs: number
  total_sets: number
  total_plays: number
  total_favourites: number
  diffs: number
  avg_stars: number | null
}

export type MapperSort =
  | 'ranked' | 'guest' | 'sets' | 'plays' | 'favourites' | 'followers' | 'diffs' | 'avg_stars' | 'username' | 'joined'
export type Order = 'asc' | 'desc'

export interface Group {
  id: number
  name: string
  short_name: string
  colour: string | null
  identifier: string
  playmodes: string[] | null
  has_listing: boolean
  has_playmodes: boolean
  is_probationary: boolean
}

export interface Badge {
  name: string | null
  image: string
  image_url: string
  'image@2x_url': string
  description: string
  url: string | null
  awarded_at: string
}

export type SetKind = 'ranked' | 'loved' | 'pending' | 'graveyard' | 'guest'

export interface SetCounts extends Record<SetKind, number> {
  all: number
}

export interface Snapshot {
  snapshot_date: string
  pp: number | null
  global_rank: number | null
  country_rank: number | null
  play_count: number | null
  hit_accuracy: number | null
}

export interface Mapper {
  osu_user_id: number
  username: string
  country_code: string | null
  avatar_url: string | null
  cover_url: string | null
  title: string | null
  title_url: string | null
  profile_colour: string | null
  join_date: string | null
  last_visit: string | null
  is_active: boolean | null
  is_supporter: boolean | null
  playmode: string | null
  interests: string | null
  account_history: unknown[] | null
  favourite_beatmapset_count: number | null
  beatmap_playcounts_count: number | null
  location: string | null
  discord: string | null
  twitter: string | null
  website: string | null
  post_count: number | null
  kudosu_total: number | null
  page: string | null
  groups: Group[]
  badges: Badge[]
  previous_usernames: string[]
  follower_count: number | null
  mapping_follower_count: number | null
  nominated_beatmapset_count: number
  profile_synced_at: string | null
  set_counts: SetCounts
  latest_snapshot: Snapshot | null
}

export interface Composition {
  all_sets: number
  ranked: number
  loved: number
  guest: number
  graveyard: number
  pending: number
  nominated: number
  diffs: number
  first_submitted: string | null
  first_ranked: string | null
  first_loved: string | null
  favourite_genre: string | null
  main_language: string | null
}

export interface ParamRange {
  key: string
  min: number | null
  avg: number | null
  max: number | null
}

export interface Activity {
  sets: number
  total_plays: number
  total_favourites: number
  avg_rating: number | null
  avg_plays_per_set: number | null
  avg_favourites_per_set: number | null
  favourites_per_100_plays: number | null
  ranked_loved_percent: number | null
  kudosu: number
}

export interface RankEntry {
  value: number
  rank: number | null
}

export interface Ranks {
  mappers: number
  followers: RankEntry
  ranked: RankEntry
  guest: RankEntry
  plays: RankEntry
  favourites: RankEntry
  kudosu: RankEntry
  nominated: RankEntry
}

export interface MapperStats {
  composition: Composition
  params: ParamRange[]
  activity: Activity
  ranks: Ranks
}

export interface HistogramBucket {
  stars: string
  from: number
  to: number
  diffs: number
}

export interface NamedCount {
  id: number
  name: string
  sets: number
}

export interface Collab {
  osu_user_id: number

  username: string | null
  avatar_url: string

  in_database: boolean
  diffs: number
}

export interface MapperAnalytics {
  stars_histogram: HistogramBucket[]

  sets_by_status: { status: string; sets: number }[]

  guest_sets_by_status: { status: string; sets: number }[]
  sets_by_year: { year: number; sets: number }[]
  modes: { mode: string; diffs: number }[]
  genres: NamedCount[]
  languages: NamedCount[]
  collabs: Collab[]
}

export interface MonthActivity {
  month: string
  sets: number
}

export interface HistoryPoint extends Snapshot {
  follower_count: number | null
  mapping_follower_count: number | null
  ranked_beatmapset_count: number | null
  loved_beatmapset_count: number | null
  pending_beatmapset_count: number | null
  graveyard_beatmapset_count: number | null
  guest_beatmapset_count: number | null
  favourite_beatmapset_count: number | null
}

export interface SetCard {
  kind: SetKind
  osu_beatmapset_id: number
  artist: string
  title: string
  creator: string
  status: string
  favourite_count: number | null
  play_count: number | null
  cover_url: string | null
  submitted_date: string | null
  ranked_date: string | null
  last_updated: string
  diffs: number
  max_stars: number | null
  stars: number[] | null
}

export type SetSort = 'updated' | 'date' | 'plays' | 'favourites' | 'title'

export interface GlobalAnalytics {
  overview: Overview
  stars_histogram: HistogramBucket[]
  sets_by_status: { status: string; sets: number }[]
  sets_by_year: { year: number; sets: number }[]
  modes: { mode: string; diffs: number }[]
  genres: NamedCount[]
  languages: NamedCount[]
}

export interface Overview {
  mappers_total: number
  mappers_loaded: number
  beatmapsets: number
  beatmaps: number
  last_profile_sync: string | null
  first_snapshot_date: string | null
  last_snapshot_date: string | null
}

export type LeaderboardName =
  | 'ranked' | 'popular' | 'followers' | 'kudosu' | 'guest' | 'hardest-maps' | 'popular-sets' | 'pp' | 'growth'

export type LeaderboardRow = Record<string, string | number | null>

export interface BeatmapDetail {
  osu_beatmap_id: number
  version: string
  mode: string
  difficulty_rating: number | null
  total_length: number | null
  bpm: number | null
  cs: number | null
  ar: number | null
  od: number | null
  hp: number | null
  max_combo: number | null
  playcount: number | null
  passcount: number | null
}

export interface BeatmapsetDetail {
  osu_beatmapset_id: number
  user_id: number | null
  creator: string | null
  artist: string
  artist_unicode: string | null
  title: string
  title_unicode: string | null
  source: string | null
  tags: string | null
  status: string
  genre_id: number | null
  language_id: number | null
  bpm: number | null
  favourite_count: number | null
  play_count: number | null
  nsfw: boolean | null
  video: boolean | null
  storyboard: boolean | null
  cover_url: string | null
  submitted_date: string | null
  ranked_date: string | null
  last_updated: string
  beatmaps: BeatmapDetail[]
  history: { snapshot_date: string; favourite_count: number | null; play_count: number | null }[]
}
