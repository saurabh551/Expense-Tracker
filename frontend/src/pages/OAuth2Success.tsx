import { useEffect } from "react"
import { useNavigate, useSearchParams } from "react-router-dom"

import { useAuth } from "../context/AuthContext"

// Google OAuth callback: the backend redirects here with ?token=<JWT>
function OAuth2Success() {
  const [searchParams] = useSearchParams()
  const { login } = useAuth()
  const navigate = useNavigate()

  useEffect(() => {
    const token = searchParams.get("token")

    if (token) {
      login(token)
      navigate("/dashboard", { replace: true })
    } else {
      navigate("/login", { replace: true })
    }
  }, [searchParams, login, navigate])

  return (
    <div className="min-h-screen bg-slate-950 flex items-center justify-center px-4">
      <p className="text-sm text-slate-400">Signing you in...</p>
    </div>
  )
}

export default OAuth2Success
