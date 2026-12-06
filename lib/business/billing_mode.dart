import '../l10n/app_localizations.dart';

const hourlyBillingMode = 'HOURLY';
const taskBillingMode = 'TASK';
const combinedBillingMode = 'COMBINED';

/// Finalized report time contributes to this mode's total.
bool billingModeBillsTime(String mode) => mode != taskBillingMode;

/// Completed billable task prices contribute to this mode's total.
bool billingModeBillsTasks(String mode) => mode != hourlyBillingMode;

AppMessage billingModeLabel(String value) => switch (value) {
  taskBillingMode => AppMessage.billingPerTask,
  combinedBillingMode => AppMessage.billingCombined,
  _ => AppMessage.quoteScopeHourlyMode,
};
