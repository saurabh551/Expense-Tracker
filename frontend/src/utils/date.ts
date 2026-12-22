// Date helpers that use the browser's LOCAL time zone.
// Don't use toISOString() for these: it converts to UTC, so in IST
// (UTC+5:30) it returns yesterday's date between 00:00 and 05:30.

function pad(value: number): string {
  return String(value).padStart(2, "0")
}

// "YYYY-MM-DD" for today (or the given date) in local time
export function toLocalDateString(date: Date = new Date()): string {
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}

// "YYYY-MM" for the current (or given) month in local time
export function toLocalMonthString(date: Date = new Date()): string {
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}`
}
