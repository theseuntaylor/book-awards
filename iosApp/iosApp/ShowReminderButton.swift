import SwiftUI

struct ShowReminderButton: View {
    @EnvironmentObject private var model: AppModel

    var body: some View {
        Button {
            Task { await model.toggleShowReminders() }
        } label: {
            Image(systemName: model.showRemindersOn ? "bell.fill" : "bell")
        }
        .accessibilityLabel(model.showRemindersOn ? "Turn off show reminders" : "Remind me about shows I want to see")
    }
}
