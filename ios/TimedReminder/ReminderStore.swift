import Foundation
import SwiftUI
import UserNotifications

struct Reminder: Codable, Identifiable {
    var id = UUID()
    var date: Date
    var content: String
    var isCountdown: Bool
}

@MainActor
final class ReminderStore: ObservableObject {
    @Published private(set) var reminders: [Reminder]
    private let notifications = UNUserNotificationCenter.current()
    private static let storageKey = "scheduledReminders"

    init() {
        if let data = UserDefaults.standard.data(forKey: Self.storageKey),
           let saved = try? JSONDecoder().decode([Reminder].self, from: data) {
            reminders = saved
        } else {
            reminders = []
        }
    }

    func save(id: UUID, date: Date, content: String, countdownMinutes: Int?, isCountdown: Bool) async throws {
        var settings = await notifications.notificationSettings()
        if settings.authorizationStatus == .notDetermined {
            _ = try await notifications.requestAuthorization(options: [.alert, .sound, .badge])
            settings = await notifications.notificationSettings()
        }
        guard settings.authorizationStatus == .authorized
            || settings.authorizationStatus == .provisional
            || settings.authorizationStatus == .ephemeral else {
            throw SaveError.notificationsDisabled
        }

        let pending = await notifications.pendingNotificationRequests()
        guard pending.count < 64 || pending.contains(where: { $0.identifier == id.uuidString }) else {
            throw SaveError.tooManyReminders
        }
        let target: Date
        let trigger: UNNotificationTrigger
        if let countdownMinutes {
            let interval = TimeInterval(countdownMinutes * 60)
            guard interval > 0 else { throw SaveError.futureDateRequired }
            target = Date.now.addingTimeInterval(interval)
            trigger = UNTimeIntervalNotificationTrigger(timeInterval: interval, repeats: false)
        } else {
            guard date > .now else { throw SaveError.futureDateRequired }
            target = date
            let units: Set<Calendar.Component> = [.year, .month, .day, .hour, .minute, .second]
            var components = Calendar.current.dateComponents(units, from: date)
            components.timeZone = .current
            trigger = UNCalendarNotificationTrigger(dateMatching: components, repeats: false)
        }

        let notification = UNMutableNotificationContent()
        notification.title = "定时提醒"
        notification.body = content.isEmpty ? "你有一条提醒到时间了" : content
        notification.sound = .default
        try await notifications.add(UNNotificationRequest(identifier: id.uuidString, content: notification, trigger: trigger))

        reminders.removeAll { $0.id == id }
        reminders.append(Reminder(id: id, date: target, content: content, isCountdown: isCountdown))
        persist()
    }

    func remove(_ reminder: Reminder) {
        notifications.removePendingNotificationRequests(withIdentifiers: [reminder.id.uuidString])
        notifications.removeDeliveredNotifications(withIdentifiers: [reminder.id.uuidString])
        reminders.removeAll { $0.id == reminder.id }
        persist()
    }

    private func persist() {
        if let encoded = try? JSONEncoder().encode(reminders) {
            UserDefaults.standard.set(encoded, forKey: Self.storageKey)
        }
    }
}

enum SaveError: LocalizedError {
    case notificationsDisabled
    case futureDateRequired
    case tooManyReminders

    var errorDescription: String? {
        switch self {
        case .notificationsDisabled: "请在 iOS「设置」中允许定时提醒发送通知。"
        case .futureDateRequired: "请选择未来的时间，或设置至少 1 分钟的倒计时。"
        case .tooManyReminders: "最多可同时安排 64 条提醒。请先取消一条，再添加新的提醒。"
        }
    }
}
