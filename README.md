# gru-module-appointment-alert

## Reminders of the appointments

The daemon `AppointmentReminderDaemon` sends the reminders configured on the workflow task, by e-mail and by SMS (an e-mail to the SMS service).

*   A reminder is recorded on the appointment (column `notification`, the rank of the last reminder) before it is sent: neither a failure after the sending nor two instances that run the daemon at the same time send it twice. It is not sent when the appointment was cancelled meanwhile.
*   The furthest reminder from the appointment goes first, then the smallest rank for the same number of days. Only the reminders that come after the last one recorded are sent: two reminders of the same day are sent once each, and a further reminder is not sent after a closer one. When the recorded reminder is no longer configured, the reminders due are sent.
*   When an appointment is moved to another date or time, `plugin-appointment` puts the rank back to 0: the reminders of the new date are sent.
*   When nothing could be sent, the record is removed and the reminder is tried again at the next run, while the appointment is in the period of the reminder. When one of the two messages is sent, the reminder stays recorded and the other one is not tried again: neither an SMS that failed after the e-mail, nor an e-mail that failed before the SMS.
*   The state of the appointment is changed after the sending. When this change fails, an error is logged and the reminder is not sent again.

Limits: when a reminder fails and a later one of the same day is sent in the same run, the first one is not tried again. A reminder being sent while the appointment is moved may be recorded for the new date. When the server stops between the record and the sending, this reminder is lost. "Sent" means put in the mail queue of the core: a mail that the SMTP server refuses later is not seen by this module.
