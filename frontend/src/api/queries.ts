import { useQuery } from '@tanstack/react-query'
import { get } from './client'
import type { Home } from './types'

export const homeKey = ['home']

export const useHome = () => useQuery({ queryKey: homeKey, queryFn: () => get<Home>('/api/home') })
