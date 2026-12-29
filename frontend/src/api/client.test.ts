import { expect, test } from 'vitest'
import { mockApi, mockLocation } from '@/test/mockApi'
import { ApiError, get, post } from './client'

test('a GET is same-origin with credentials and answers the body', async () => {
  const calls = mockApi({ 'GET /api/home': { body: { greeting: 'Thursday 17 December' } } })

  await expect(get('/api/home')).resolves.toEqual({ greeting: 'Thursday 17 December' })
  expect(calls[0].credentials).toBe('same-origin')
})

test('a POST sends the XSRF-TOKEN cookie in the X-XSRF-TOKEN header', async () => {
  document.cookie = 'XSRF-TOKEN=token-1'
  const calls = mockApi({ 'POST /api/x': { body: {} } })

  await post('/api/x', { exercise: 'Back squat' })

  expect(calls[0].headers.get('X-XSRF-TOKEN')).toBe('token-1')
  expect(calls[0].headers.get('Content-Type')).toBe('application/json')
  expect(calls[0].body).toEqual({ exercise: 'Back squat' })
})

test.each([401, 403])('a %i sends the Athlete to the sign-in page', async (status) => {
  const assign = mockLocation()
  mockApi({ 'GET /api/home': { status } })

  await expect(get('/api/home')).rejects.toBeInstanceOf(ApiError)
  expect(assign).toHaveBeenCalledExactlyOnceWith('/login')
})

test('a Problem becomes an error carrying its status and detail', async () => {
  const assign = mockLocation()
  mockApi({
    'POST /api/x': { status: 409, body: { detail: 'thu-boxing on 2026-12-17 is already logged' } },
  })

  await expect(post('/api/x')).rejects.toMatchObject({
    status: 409,
    message: 'thu-boxing on 2026-12-17 is already logged',
  })
  expect(assign).not.toHaveBeenCalled()
})
