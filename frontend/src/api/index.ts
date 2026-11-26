import { http } from './client'
import type {
  BeatmapsetDetail, GlobalAnalytics, HistoryPoint, LeaderboardName, LeaderboardRow, Mapper, MapperAnalytics,
  MapperRow, MapperSort, MapperStats, MonthActivity, Order, Overview, Page, SetCard, SetSort,
} from './types'

export * from './types'
export { errorMessage } from './client'

export const getOverview = () => http.get<Overview>('/api/overview').then((r) => r.data)

export const getGlobalAnalytics = () => http.get<GlobalAnalytics>('/api/analytics/global').then((r) => r.data)

export interface MappersQuery {
  q?: string
  match?: 'prefix' | 'contains'
  sort?: MapperSort
  order?: Order
  limit?: number
  offset?: number
}

export const getMappers = (params: MappersQuery = {}) =>
  http.get<Page<MapperRow>>('/api/mappers', { params }).then((r) => r.data)

export const getMapper = (id: number) => http.get<Mapper>(`/api/mappers/${id}`).then((r) => r.data)

export const getMapperStats = (id: number) => http.get<MapperStats>(`/api/mappers/${id}/stats`).then((r) => r.data)

export const getMapperAnalytics = (id: number) =>
  http.get<MapperAnalytics>(`/api/mappers/${id}/analytics`).then((r) => r.data)

export const getMapperActivity = (id: number) =>
  http.get<MonthActivity[]>(`/api/mappers/${id}/activity`).then((r) => r.data)

export const getMapperHistory = (id: number, days = 365) =>
  http.get<HistoryPoint[]>(`/api/mappers/${id}/history`, { params: { days } }).then((r) => r.data)

export interface SetsQuery {
  kind?: 'all' | 'ranked' | 'loved' | 'pending' | 'graveyard' | 'guest'
  sort?: SetSort
  order?: Order
  limit?: number
  offset?: number
}

export const getMapperSets = (id: number, params: SetsQuery = {}) =>
  http.get<Page<SetCard>>(`/api/mappers/${id}/beatmapsets`, { params }).then((r) => r.data)

export const getBeatmapset = (id: number) =>
  http.get<BeatmapsetDetail>(`/api/beatmapsets/${id}`).then((r) => r.data)

export interface LeaderboardQuery {
  limit?: number
  days?: number

  sort?: 'favourites' | 'plays'

  status?: 'ranked_loved' | 'ranked' | 'loved' | 'all'
}

export const getLeaderboard = (name: LeaderboardName, params: LeaderboardQuery = {}) =>
  http.get<LeaderboardRow[]>(`/api/leaderboards/${name}`, { params }).then((r) => r.data)
