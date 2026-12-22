import { useCallback, useEffect, useRef, useState } from "react"

import {
  getNotifications,
  markAllNotificationsRead,
  markNotificationRead,
} from "../services/notificationService"

import type { NotificationList } from "../types/notification"

// Budget alerts are created asynchronously by the Kafka consumer,
// so the bell polls the API instead of waiting for a page reload.
const POLL_INTERVAL_MS = 30_000

function NotificationBell() {
  const [data, setData] = useState<NotificationList>({
    notifications: [],
    unreadCount: 0,
  })
  const [open, setOpen] = useState(false)

  const containerRef = useRef<HTMLDivElement>(null)

  const refresh = useCallback(async () => {
    try {
      const result = await getNotifications()
      setData(result)
    } catch (error) {
      // A 401 is handled globally by the api.ts interceptor
      console.error("Failed to load notifications:", error)
    }
  }, [])

  // Load once, then poll
  useEffect(() => {
    const first = setTimeout(refresh, 0)
    const interval = setInterval(refresh, POLL_INTERVAL_MS)

    return () => {
      clearTimeout(first)
      clearInterval(interval)
    }
  }, [refresh])

  // Close the dropdown on an outside click
  useEffect(() => {
    if (!open) {
      return
    }

    const handleClick = (event: MouseEvent) => {
      if (
        containerRef.current &&
        !containerRef.current.contains(event.target as Node)
      ) {
        setOpen(false)
      }
    }

    document.addEventListener("mousedown", handleClick)
    return () => document.removeEventListener("mousedown", handleClick)
  }, [open])

  const toggle = () => {
    const next = !open
    setOpen(next)

    if (next) {
      refresh()
    }
  }

  const handleMarkRead = async (id: number) => {
    try {
      await markNotificationRead(id)
      await refresh()
    } catch (error) {
      console.error("Failed to mark notification as read:", error)
    }
  }

  const handleMarkAllRead = async () => {
    try {
      await markAllNotificationsRead()
      await refresh()
    } catch (error) {
      console.error("Failed to mark notifications as read:", error)
    }
  }

  return (
    <div ref={containerRef} className="relative">

      <button
        type="button"
        onClick={toggle}
        aria-label={`Notifications (${data.unreadCount} unread)`}
        className="relative w-10 h-10 rounded-full flex items-center justify-center text-slate-500 hover:bg-slate-100 hover:text-slate-800 transition"
      >
        <svg
          xmlns="http://www.w3.org/2000/svg"
          viewBox="0 0 24 24"
          fill="none"
          stroke="currentColor"
          strokeWidth={2}
          className="w-5 h-5"
        >
          <path
            strokeLinecap="round"
            strokeLinejoin="round"
            d="M15 17h5l-1.4-1.4A2 2 0 0 1 18 14.2V11a6 6 0 1 0-12 0v3.2a2 2 0 0 1-.6 1.4L4 17h5m6 0v1a3 3 0 1 1-6 0v-1m6 0H9"
          />
        </svg>

        {data.unreadCount > 0 && (
          <span className="absolute -top-0.5 -right-0.5 min-w-5 h-5 px-1 rounded-full bg-red-500 text-white text-xs font-semibold flex items-center justify-center">
            {data.unreadCount > 9 ? "9+" : data.unreadCount}
          </span>
        )}
      </button>

      {open && (
        <div className="absolute right-0 mt-2 w-80 bg-white rounded-xl border border-slate-200 shadow-lg z-20 overflow-hidden">

          <div className="px-4 py-3 border-b border-slate-100 flex items-center justify-between">
            <p className="text-sm font-semibold text-slate-900">
              Budget alerts
            </p>

            {data.unreadCount > 0 && (
              <button
                type="button"
                onClick={handleMarkAllRead}
                className="text-xs font-medium text-indigo-600 hover:text-indigo-800"
              >
                Mark all as read
              </button>
            )}
          </div>

          {data.notifications.length === 0 ? (
            <p className="px-4 py-6 text-sm text-center text-slate-400">
              No alerts yet.
            </p>
          ) : (
            <ul className="max-h-96 overflow-y-auto divide-y divide-slate-100">
              {data.notifications.map((notification) => (
                <li
                  key={notification.id}
                  className={`px-4 py-3 ${notification.read ? "" : "bg-indigo-50/50"}`}
                >
                  <div className="flex items-start gap-3">

                    <span
                      className={`mt-0.5 text-sm ${
                        notification.type === "BUDGET_EXCEEDED"
                          ? "text-red-600"
                          : "text-amber-500"
                      }`}
                    >
                      ⚠
                    </span>

                    <div className="flex-1 min-w-0">
                      <p className="text-sm text-slate-800">
                        {notification.message}
                      </p>

                      <p className="mt-1 text-xs text-slate-400">
                        {new Date(notification.createdAt).toLocaleString()}
                      </p>
                    </div>

                    {!notification.read && (
                      <button
                        type="button"
                        onClick={() => handleMarkRead(notification.id)}
                        className="text-xs text-slate-400 hover:text-indigo-600 whitespace-nowrap"
                      >
                        Mark read
                      </button>
                    )}

                  </div>
                </li>
              ))}
            </ul>
          )}

        </div>
      )}

    </div>
  )
}

export default NotificationBell
