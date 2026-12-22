import axios from "axios"

const api = axios.create({
  baseURL: "http://localhost:8080/api",
  headers: {
    "Content-Type": "application/json",
  },
})

api.interceptors.request.use((config) => {
  const token = localStorage.getItem("token")

  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }

  return config
})

// A 401 on a protected call means the token is missing, expired or invalid:
// clear it and send the user back to the login page.
// Auth endpoints are skipped so the Login/Register pages can show their own errors.
api.interceptors.response.use(
  (response) => response,
  (error) => {
    const status = error?.response?.status
    const url: string = error?.config?.url ?? ""

    if (status === 401 && !url.startsWith("/auth/")) {
      localStorage.removeItem("token")

      if (window.location.pathname !== "/login") {
        // Full page load so AuthContext re-reads localStorage
        window.location.replace("/login")
      }
    }

    return Promise.reject(error)
  }
)

export default api