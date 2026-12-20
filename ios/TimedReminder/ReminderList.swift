import SwiftUI

struct ReminderList: View {
    @ObservedObject var store: ReminderStore
    @State private var editor: ReminderDraft?

    var body: some View {
        NavigationStack {
            TimelineView(.periodic(from: .now, by: 1)) { timeline in
                let pending = store.reminders.filter { $0.date > timeline.date }.sorted { $0.date < $1.date }
                let history = store.reminders.filter { $0.date <= timeline.date }.sorted { $0.date > $1.date }
                List {
                    Section("待提醒") {
                        if pending.isEmpty {
                            Text("还没有安排提醒").foregroundStyle(.secondary)
                        }
                        ForEach(pending) { reminder in
                            Button {
                                editor = ReminderDraft(reminder: reminder)
                            } label: {
                                row(reminder, now: timeline.date)
                            }
                            .buttonStyle(.plain)
                            .swipeActions {
                                Button("取消提醒", role: .destructive) { store.remove(reminder) }
                            }
                        }
                    }
                    if !history.isEmpty {
                        Section("历史记录") {
                            ForEach(history) { reminder in
                                row(reminder, now: timeline.date)
                                    .swipeActions {
                                        Button("删除", role: .destructive) { store.remove(reminder) }
                                    }
                            }
                        }
                    }
                }
            }
            .navigationTitle("定时提醒")
            .toolbar {
                ToolbarItem(placement: .primaryAction) {
                    Menu {
                        Button {
                            editor = ReminderDraft(countdown: false)
                        } label: {
                            Label("指定时间提醒", systemImage: "calendar")
                        }
                        Button {
                            editor = ReminderDraft(countdown: true)
                        } label: {
                            Label("倒计时提醒", systemImage: "timer")
                        }
                    } label: {
                        Label("添加提醒", systemImage: "plus")
                    }
                }
            }
            .sheet(item: $editor) { draft in
                ReminderEditor(store: store, draft: draft)
            }
        }
    }

    private func row(_ reminder: Reminder, now: Date) -> some View {
        VStack(alignment: .leading, spacing: 5) {
            Text(reminder.content.isEmpty ? "定时提醒" : reminder.content).font(.headline)
            Text(reminder.date.formatted(date: .abbreviated, time: .shortened))
                .font(.subheadline)
                .foregroundStyle(.secondary)
            if reminder.date > now && reminder.isCountdown {
                Text(timerInterval: now...reminder.date, countsDown: true, showsHours: true)
                    .font(.subheadline.monospacedDigit())
                    .foregroundStyle(Color.accentColor)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .contentShape(Rectangle())
    }
}

struct ReminderDraft: Identifiable {
    let id: UUID
    let editing: Bool
    let countdown: Bool
    var date: Date
    var content: String

    init(countdown: Bool) {
        id = UUID()
        editing = false
        self.countdown = countdown
        date = Calendar.current.nextDate(after: .now, matching: DateComponents(second: 0), matchingPolicy: .nextTime)
            ?? .now.addingTimeInterval(60)
        content = ""
    }

    init(reminder: Reminder) {
        id = reminder.id
        editing = true
        countdown = reminder.isCountdown
        date = reminder.date
        content = reminder.content
    }
}

struct ReminderEditor: View {
    @Environment(\.dismiss) private var dismiss
    @ObservedObject var store: ReminderStore
    @State var draft: ReminderDraft
    @State private var hours = 0
    @State private var minutes = 5
    @State private var saving = false
    @State private var errorMessage = ""
    @State private var showingError = false

    private var startingCountdown: Bool { draft.countdown && !draft.editing }
    private var duration: Int { hours * 60 + minutes }

    var body: some View {
        NavigationStack {
            Form {
                if startingCountdown {
                    Section("倒计时时长") {
                        HStack {
                            Picker("小时", selection: $hours) {
                                ForEach(0..<100) { Text("\($0) 小时").tag($0) }
                            }
                            Picker("分钟", selection: $minutes) {
                                ForEach(0..<60) { Text("\($0) 分钟").tag($0) }
                            }
                        }
                        .pickerStyle(.wheel)
                        .frame(height: 135)
                    }
                } else {
                    DatePicker("提醒时间", selection: $draft.date, displayedComponents: [.date, .hourAndMinute])
                }
                TextField("提醒内容（可选）", text: $draft.content, axis: .vertical)
                    .lineLimit(1...4)
            }
            .navigationTitle(draft.editing ? "编辑提醒" : startingCountdown ? "倒计时提醒" : "指定时间提醒")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("取消") { dismiss() }.disabled(saving)
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button(startingCountdown ? "开始" : "保存") { save() }
                        .disabled(saving || (startingCountdown && duration == 0))
                }
            }
            .interactiveDismissDisabled(saving)
            .alert("无法保存提醒", isPresented: $showingError) {
                Button("知道了", role: .cancel) {}
            } message: {
                Text(errorMessage)
            }
        }
    }

    private func save() {
        saving = true
        Task {
            defer { saving = false }
            do {
                try await store.save(id: draft.id, date: draft.date,
                    content: draft.content.trimmingCharacters(in: .whitespacesAndNewlines),
                    countdownMinutes: startingCountdown ? duration : nil, isCountdown: draft.countdown)
                dismiss()
            } catch {
                errorMessage = error.localizedDescription
                showingError = true
            }
        }
    }
}
