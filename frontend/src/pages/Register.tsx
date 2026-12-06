import { useState } from "react"
import { useNavigate } from "react-router-dom"

import { register } from "../services/authService"
import { useAuth } from "../context/AuthContext"

function Register() {
  const navigate = useNavigate()
  const { login } = useAuth()

  const [username, setUsername] = useState("")
  const [password, setPassword] = useState("")
  const [confirmPassword, setConfirmPassword] = useState("")

  const [error, setError] = useState("")
  const [success, setSuccess] = useState("")
  const [loading, setLoading] = useState(false)

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault()

    setError("")
    setSuccess("")

    const trimmedUsername = username.trim()

    if (trimmedUsername.length < 3) {
      setError("Username must be at least 3 characters.")
      return
    }

    if (trimmedUsername.length > 30) {
      setError("Username must not exceed 30 characters.")
      return
    }

    if (!/^[a-zA-Z0-9_]+$/.test(trimmedUsername)) {
      setError("Username can contain only letters, numbers and underscore.")
      return
    }

    if (password.length < 8) {
      setError("Password must be at least 8 characters.")
      return
    }

    if (password.length > 100) {
      setError("Password must not exceed 100 characters.")
      return
    }

    if (!/[A-Z]/.test(password)) {
      setError("Password must contain at least one uppercase letter.")
      return
    }

    if (!/[a-z]/.test(password)) {
      setError("Password must contain at least one lowercase letter.")
      return
    }

    if (!/[0-9]/.test(password)) {
      setError("Password must contain at least one number.")
      return
    }

    if (!/[@#$%^&*!]/.test(password)) {
      setError("Password must contain at least one special character (@#$%^&*!).")
      return
    }

    if (password !== confirmPassword) {
      setError("Passwords do not match.")
      return
    }

    try {
      setLoading(true)

      const response = await register({
        username: trimmedUsername,
        password,
      })

      // Automatically log in after successful registration
      if (response.token) {
        login(response.token)
        navigate("/dashboard")
        return
      }

      setSuccess("Account created successfully. Please sign in.")

      setTimeout(() => {
        navigate("/login")
      }, 1000)

    } catch (error: any) {
      console.error("Registration failed:", error)

      const message =
        error?.response?.data?.message ||
        error?.response?.data ||
        "Unable to create account."

      setError(
        typeof message === "string"
          ? message
          : "Unable to create account."
      )

    } finally {
      setLoading(false)
    }
  }

  const handleGoogleLogin = () => {
    window.location.href =
      "http://localhost:8080/oauth2/authorization/google"
  }

  return (
    <div className="min-h-screen bg-slate-950 flex items-center justify-center px-4">
      <div className="w-full max-w-md">

        {/* Brand */}
        <div className="text-center mb-6">
          <div className="inline-flex items-center justify-center w-12 h-12 rounded-2xl bg-indigo-600 mb-3 shadow-lg shadow-indigo-600/20">
            <span className="text-2xl font-bold text-white">$</span>
          </div>

          <h1 className="text-2xl font-bold text-white">
            ExpenseTracker
          </h1>

          <p className="text-sm text-slate-400 mt-1">
            Start managing your money smarter.
          </p>
        </div>

        {/* Register Card */}
        <div className="bg-white rounded-2xl shadow-2xl shadow-black/40 ring-1 ring-white/10 p-8">

          <div className="mb-6">
            <h2 className="text-xl font-semibold text-slate-900">
              Create account
            </h2>

            <p className="text-sm text-slate-500 mt-1">
              Create an account to start tracking expenses.
            </p>
          </div>

          {/* Error */}
          {error && (
            <div className="mb-5 rounded-xl border border-red-200 bg-red-50 px-4 py-3">
              <p className="text-sm text-red-600">{error}</p>
            </div>
          )}

          {/* Success */}
          {success && (
            <div className="mb-5 rounded-xl border border-green-200 bg-green-50 px-4 py-3">
              <p className="text-sm text-green-600">{success}</p>
            </div>
          )}

          <form onSubmit={handleSubmit} className="space-y-5">

            {/* Username */}
            <div>
              <label
                htmlFor="username"
                className="block text-sm font-medium text-slate-700 mb-2"
              >
                Username
              </label>

              <input
                id="username"
                type="text"
                value={username}
                onChange={(e) => setUsername(e.target.value)}
                placeholder="Choose a username"
                className="w-full rounded-xl border border-slate-300 px-4 py-3 text-slate-900 outline-none transition focus:border-indigo-500 focus:ring-2 focus:ring-indigo-500/20"
                required
              />

              <p className="text-xs text-slate-400 mt-1.5">
                3–30 characters • letters, numbers and underscore
              </p>
            </div>

            {/* Password */}
            <div>
              <label
                htmlFor="password"
                className="block text-sm font-medium text-slate-700 mb-2"
              >
                Password
              </label>

              <input
                id="password"
                type="password"
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                placeholder="Create a strong password"
                className="w-full rounded-xl border border-slate-300 px-4 py-3 text-slate-900 outline-none transition focus:border-indigo-500 focus:ring-2 focus:ring-indigo-500/20"
                required
              />

              <p className="text-xs text-slate-400 mt-1.5">
                8+ characters with uppercase, lowercase, number and special character
              </p>
            </div>

            {/* Confirm Password */}
            <div>
              <label
                htmlFor="confirmPassword"
                className="block text-sm font-medium text-slate-700 mb-2"
              >
                Confirm password
              </label>

              <input
                id="confirmPassword"
                type="password"
                value={confirmPassword}
                onChange={(e) => setConfirmPassword(e.target.value)}
                placeholder="Confirm your password"
                className="w-full rounded-xl border border-slate-300 px-4 py-3 text-slate-900 outline-none transition focus:border-indigo-500 focus:ring-2 focus:ring-indigo-500/20"
                required
              />
            </div>

            {/* Submit */}
            <button
              type="submit"
              disabled={loading}
              className="w-full rounded-xl bg-indigo-600 py-3.5 font-semibold text-white transition hover:bg-indigo-700 active:scale-[0.99] disabled:opacity-50 disabled:cursor-not-allowed"
            >
              {loading ? "Creating account..." : "Create account"}
            </button>

          </form>

          {/* OR Separator */}
          <div className="flex items-center gap-4 my-6">
            <div className="flex-1 border-t border-slate-200" />

            <span className="text-sm text-slate-400 font-medium">
              OR
            </span>

            <div className="flex-1 border-t border-slate-200" />
          </div>

          {/* Google Login Button */}
          <button
            type="button"
            onClick={handleGoogleLogin}
            className="w-full flex items-center justify-center gap-3 rounded-xl border border-slate-300 bg-white py-3.5 font-semibold text-slate-700 transition hover:bg-slate-50 hover:border-slate-400 active:scale-[0.99]"
          >
            {/* Google Logo */}
            <svg
              xmlns="http://www.w3.org/2000/svg"
              viewBox="0 0 48 48"
              className="w-5 h-5 flex-shrink-0"
            >
              <path
                fill="#EA4335"
                d="M24 9.5c3.54 0 6.71 1.22 9.21 3.6l6.85-6.85C35.9 2.38 30.47 0 24 0 14.62 0 6.51 5.38 2.01 13.22l7.98 6.19C11.91 13.72 17.47 9.5 24 9.5z"
              />

              <path
                fill="#4285F4"
                d="M46.98 24.55c0-1.57-.15-3.09-.38-4.55H24v9.02h12.94c-.58 2.96-2.26 5.48-4.71 7.18l7.58 5.88c4.42-4.08 7.17-10.08 7.17-17.53z"
              />

              <path
                fill="#FBBC05"
                d="M9.99 28.59A14.4 14.4 0 0 1 9.22 24c0-1.59.27-3.13.76-4.59l-7.98-6.19A23.9 23.9 0 0 0 0 24c0 3.87.93 7.52 2.01 10.78l7.98-6.19z"
              />

              <path
                fill="#34A853"
                d="M24 48c6.48 0 11.93-2.13 15.91-5.92l-7.58-5.88c-2.1 1.4-4.78 2.3-8.33 2.3-6.53 0-12.09-4.22-14.01-10.09l-7.98 6.19C6.51 42.62 14.62 48 24 48z"
              />
            </svg>

            <span>Continue with Google</span>
          </button>

          {/* Sign in link */}
          <div className="mt-6 text-center text-sm text-slate-500">
            Already have an account?{" "}
            <button
              type="button"
              onClick={() => navigate("/login")}
              className="font-semibold text-indigo-600 hover:text-indigo-700"
            >
              Sign in
            </button>
          </div>

        </div>

        <p className="text-center text-xs text-slate-500 mt-6">
          Secure expense management
        </p>

      </div>
    </div>
  )
}

export default Register
