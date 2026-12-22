export type NotificationType = "BUDGET_WARNING" | "BUDGET_EXCEEDED"

export interface AppNotification {
  id: number
  type: NotificationType
  categoryId: number
  categoryName: string
  month: string
  message: string
  monthlyTotal: number
  budgetLimit: number
  read: boolean
  createdAt: string
}

export interface NotificationList {
  notifications: AppNotification[]
  unreadCount: number
}
