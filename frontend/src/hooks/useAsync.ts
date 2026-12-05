import { useEffect, useState } from 'react'
import { errorMessage } from '../api/projects'

export function useLoad<T>(load: () => Promise<T>) {
  const [value, setValue] = useState<T>()
  const [error, setError] = useState('')
  useEffect(() => {
    let current = true
    setValue(undefined)
    setError('')
    load().then(value => current && setValue(value)).catch(error => current && setError(errorMessage(error)))
    return () => { current = false }
  }, [load])
  return { value, setValue, error }
}

export function useAction() {
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [message, setMessage] = useState('')
  async function run(action: () => Promise<void>) {
    setBusy(true)
    setError('')
    setMessage('')
    try { await action() }
    catch (error) { setError(errorMessage(error)) }
    finally { setBusy(false) }
  }
  return { busy, error, message, setMessage, run }
}
