import axios from 'axios'
import type { Analysis, Group, Job, Plan, Project, Report } from '../types/models'

const api = axios.create({ baseURL: '/api/projects', timeout: 60_000 })
const data = async <T>(request: Promise<{ data: T }>) => (await request).data

export const projects = {
  list: () => data(api.get<Project[]>('')),
  get: (id: string) => data(api.get<Project>('/' + id)),
  zip: (file: File) => {
    const form = new FormData()
    form.append('file', file)
    return data(api.post<Project>('/upload', form))
  },
  git: (url: string) => data(api.post<Project>('/import-git', { url })),
  analyze: (id: string) => data(api.post<Analysis>(`/${id}/analyze`)),
  analysis: (id: string) => data(api.get<Analysis>(`/${id}/analysis`)),
  propose: (id: string) => data(api.post<Plan>(`/${id}/decomposition`)),
  plan: (id: string) => data(api.get<Plan>(`/${id}/decomposition`)),
  save: (id: string, groups: Group[]) => data(api.put<Plan>(`/${id}/decomposition`, { groups })),
  approve: (id: string) => data(api.post<Plan>(`/${id}/decomposition/validate`)),
  transform: (id: string) => data(api.post<Job>(`/${id}/transform`)),
  job: (id: string) => data(api.get<Job>(`/${id}/transformation`)),
  validate: (id: string) => data(api.post<Job>(`/${id}/validate`)),
  report: (id: string) => data(api.get<Report>(`/${id}/report`)),
  download: (id: string) => `/api/projects/${id}/download`,
}

export function errorMessage(error: unknown) {
  if (axios.isAxiosError(error)) {
    const detail = error.response?.data?.detail
    return typeof detail === 'string' ? detail : error.response
      ? `La requête a échoué (HTTP ${error.response.status}).` : 'Le serveur est inaccessible. Vérifiez que le backend est démarré.'
  }
  return error instanceof Error ? error.message : 'Une erreur est survenue.'
}
