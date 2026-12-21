# Monthly

Monthly: a simple monthly budget tracker for Android. You type every spend; it shows what's left of the month.

There are no bank links, no SMS reading and no accounts. Your data stays on your phone.

## Features

- **One monthly budget.** Set it on first launch and change it any time in Settings.
  Every calendar month starts again at the full budget. Nothing carries over.
- **Dashboard.** What's left this month, what you can spend per day for the rest of it,
  spend by category (donut chart), a split by how you paid, the month's spends and past months.
- **Day, Week and Month views.** Switch at the top. Day and Week show only what you spent
  (with categories and how you paid); Week adds a bar for each day, Monday to Sunday. Tap a bar
  to open that day. The budget and what's left stay in the Month view.
- **Spends for other people.** Mark a spend as for someone else, or split it and enter their
  share. Only your part counts against the budget. "Owed to you" on the dashboard lists who
  owes what; add repayments with their date, change or remove them, or write off a small remainder.
- **Savings pots.** Bills paid from a separate pot (say, for wifi and mobile) are marked with
  that pot and stay out of the monthly budget. The Month view lists them under "Outside budget".
  How you paid still shows full amounts, so it matches the card or bank statement.
- **Card bills.** Give each account a kind (Bank, Card, Cash or Balance). A card gets its
  statement close day and due day, set in Settings. Its page shows the open cycle and the last
  statement with every spend at full amount (spends for others and from pots are on the bill
  too), the totals and the due date.
- **Set aside for cards.** Turn on tracking for a card from a chosen day, with what you have
  already set aside. The card's page then says "Move ₹X now", "Covered" or how much extra is set
  aside: card spends since that day, less bills paid, less what is set aside. One tap records
  "Moved ₹X" or "Paid the bill". The dashboard shows "Move to card money" only when a card is short.
- **Statement check.** On a card's page, open a closed cycle and type in the statement's spends
  total (and, if you like, the amount and date due). Monthly compares it with what you logged
  on that card in the cycle and says "Matches" or how much more or less the statement has.
  Tick off each logged spend against the statement; "Add a missing spend" opens the add sheet
  on that card and a date in the cycle.
- **Month-end settlement.** From the 1st, the dashboard asks you to settle last month: what
  counted against the budget and the leftover to move to Savings (or the overspend taken from
  Emergency), what pots paid that month, what's still owed to you and what each card needs.
  "Mark settled" puts it away; you can undo it. Any past month's view links to its settlement.
- **Analysis.** Filter by period (a month, the last few months, or any dates), by category, by
  how you paid, by who it was for and by budget or pot. See the total, how much of it counts
  against the month's budget, a bar per category (tap to filter),
  a 6-month trend for the same filter, and the matching spends by date. Open it from the chart
  icon, or tap a category on the dashboard.
- **Quick entry.** Amount, date (spends added late count in the month of their date), one
  category, how you paid (Bank, Credit card, Cash, or your own), and an optional note.
- **Add from the notification shade.** An ongoing notification has a reply field. Type `450`,
  `450 food` or `450 food card lunch`: the amount first, then words that pick a category and
  how you paid, then a note. "Fix it" opens the spend you just added.
- **Daily reminder** ("Anything spent today?") at a time you choose.
- **Home screen widget** with what's left, the top categories and an Add button, and a
  **Quick Settings tile** that opens the add sheet.
- **Month end.** Shows what was left (move it to savings) or how far over you went.
- **Themes.** System, light or dark, plus a pure black option for AMOLED screens.
- **Backup.** Export everything to a JSON file and import it again.
- **Updates.** Settings → Check for updates looks for a newer release on GitHub and installs it.

Light on the battery: no background service and no polling. The app sets two alarms, both
inexact: the daily reminder and one just after midnight on the 1st. The internet permission
is used only for the update check (once a day at most, when you open the app, or when you tap it).

## Install

Download the APK from the [latest release](https://github.com/aadhi220/monthly/releases/latest)
and open it on your phone. Android asks you to allow installs from your browser or file manager
the first time. Requires Android 8.0 or newer.

## Build

Requirements: JDK 17 or newer and the Android SDK (set `sdk.dir` in `local.properties`, or
`ANDROID_HOME`).

```
./gradlew testDebugUnitTest   # unit tests
./gradlew assembleDebug       # debug APK: app/build/outputs/apk/debug/
./gradlew assembleRelease     # release APK (unsigned unless signing is set up)
```

Release signing reads a properties file with `storeFile`, `storePassword`, `keyAlias` and
`keyPassword`. By default it looks for `monthly-signing/signing.properties` next to the project
folder; point elsewhere with `-Pmonthly.signing=<path>` or the `MONTHLY_SIGNING` environment variable.

## How it fits together

| Path (under `app/src/main/java/app/monthly/`) | What |
|---|---|
| `domain/` | Plain Kotlin, unit tested: money in paise with Indian digit grouping, budgets, month totals (what counts against the budget, what is outside it), what people owe, card statement cycles, set-aside sums, the statement check and month-end settlement, the notification text parser, version comparison. |
| `data/` | Room database (spends, categories, accounts with kinds and card days, people, pots, repayments, card moves, statements and their ticks, settled months), repository, starting categories and accounts, JSON backup. |
| `ui/` | Jetpack Compose screens (Material 3, light and dark). |
| `notify/` | Notifications, the reminder and month alarms, the Quick Settings tile. |
| `widget/` | Glance home screen widget. |
| `update/` | GitHub release check, download and install. |

Money is stored as whole paise in a `Long`. The app uses one currency, Indian rupees (₹).
