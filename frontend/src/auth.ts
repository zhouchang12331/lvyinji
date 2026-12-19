import { defineStore } from 'pinia'
import { api, resetCsrf, type Profile } from './api'

export const useAuth = defineStore('auth', {
  state: () => ({ user: null as Profile | null, loaded: false }),
  getters: {
    isAdmin: state => state.user?.role === 'SUPER_ADMIN' || state.user?.role === 'ADMIN',
  },
  actions: {
    async refresh() {
      try {
        this.user = (await api.get<Profile>('/auth/me')).data
      } catch {
        this.user = null
      } finally {
        this.loaded = true
      }
    },
    async login(username: string, password: string) {
      this.user = (await api.post<Profile>('/auth/login', { username, password })).data
      this.loaded = true
      resetCsrf()
    },
    async logout() {
      await api.post('/auth/logout')
      this.user = null
      resetCsrf()
    },
  },
})

