import axios from 'axios'

export const http = axios.create({
  baseURL: import.meta.env.VITE_API_URL ?? (import.meta.env.PROD ? '' : 'http://localhost:8080'),
  timeout: 20_000,
})

export function errorMessage(e: unknown): string {
  if (axios.isAxiosError(e)) {
    const apiError = (e.response?.data as { error?: string } | undefined)?.error
    if (apiError) return apiError
    if (!e.response) return 'Немає зв’язку з API. Перевірте, що бекенд запущено (serve) і правильний VITE_API_URL.'
    return `Помилка сервера (${e.response.status})`
  }
  return e instanceof Error ? e.message : String(e)
}
