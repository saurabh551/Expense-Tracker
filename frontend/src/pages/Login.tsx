import { useState } from "react"
import { useNavigate } from "react-router-dom"

import { login as loginUser } from "../services/authService"
import { useAuth } from "../context/AuthContext"

function Login() {
  const [username, setUsername] = useState("")
  const [password, setPassword] = useState("")
  const [error, setError] = useState("")
  const [loading, setLoading] = useState(false)

  const { login } = useAuth()
  const navigate = useNavigate()

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    setError("")

    try {
      setLoading(true)

      const response = await loginUser({
        username,
        password,
      })

      if (!response.token) {
        setError("Login failed. Please try again.")
        return
      }

      login(response.token)
      console.log("Login successful")
      navigate("/dashboard")

    } catch (error: any) {
      console.error("Login failed:", error)

      const message =
        error?.response?.data?.message ||
        error?.response?.data ||
        "Invalid username or password."

      setError(
        typeof message === "string"
          ? message
          : "Invalid username or password."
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

        {/* Logo / Brand */}
        <div className="text-center mb-6">
          <div className="inline-flex items-center justify-center w-12 h-12 rounded-2xl bg-indigo-600 mb-3 shadow-lg shadow-indigo-600/20">
            <span className="text-2xl font-bold text-white">
              $
            </span>
          </div>

          <h1 className="text-2xl font-bold text-white">
            ExpenseTracker
          </h1>

          <p className="text-sm text-slate-400 mt-1">
            Manage your money smarter.
          </p>
        </div>

        {/* Login Card */}
        <div className="bg-white rounded-2xl shadow-2xl shadow-black/40 ring-1 ring-white/10 p-8">

          <div className="mb-6">
            <h2 className="text-xl font-semibold text-slate-900">
              Login
            </h2>

            <p className="text-sm text-slate-500 mt-1">
              Login to continue to your dashboard.
            </p>
          </div>

          {/* Error Message */}
          {error && (
            <div className="mb-5 rounded-xl border border-red-200 bg-red-50 px-4 py-3">
              <p className="text-sm text-red-600">
                {error}
              </p>
            </div>
          )}

          {/* Username / Password Login */}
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
                placeholder="Enter your username"
                className="w-full rounded-xl border border-slate-300 px-4 py-3 text-slate-900 outline-none transition focus:border-indigo-500 focus:ring-2 focus:ring-indigo-500/20"
                required
              />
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
                placeholder="Enter your password"
                className="w-full rounded-xl border border-slate-300 px-4 py-3 text-slate-900 outline-none transition focus:border-indigo-500 focus:ring-2 focus:ring-indigo-500/20"
                required
              />
            </div>

            {/* Sign In Button */}
            <button
              type="submit"
              disabled={loading}
              className="w-full rounded-xl bg-indigo-600 py-3.5 font-semibold text-white transition hover:bg-indigo-700 active:scale-[0.99] disabled:opacity-50 disabled:cursor-not-allowed"
            >
              {loading ? "Signing in..." : "Login"}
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

          {/* Sign Up Link */}
          <div className="mt-6 text-center text-sm text-slate-500">
            Don't have an account?{" "}
            <button
              type="button"
              onClick={() => navigate("/register")}
              className="font-semibold text-indigo-600 hover:text-indigo-700"
            >
              Sign up
            </button>
          </div>

        </div>

        {/* Footer */}
        <p className="text-center text-xs text-slate-500 mt-6">
          Secure expense management
        </p>

      </div>
    </div>
  )
}

export default Login
