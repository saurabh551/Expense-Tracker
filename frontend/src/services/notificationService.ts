import api from "./api"
import type { NotificationList } from "../types/notification"

export const getNotifications = async (): Promise<NotificationList> => {
  const response = await api.get<NotificationList>("/notifications")
  return response.data
}

export const markNotificationRead = async (id: number): Promise<void> => {
  await api.put(`/notifications/${id}/read`)
}

export const markAllNotificationsRead = async (): Promise<void> => {
  await api.put("/notifications/read-all")
}
