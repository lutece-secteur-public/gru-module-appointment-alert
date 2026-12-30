/*
 * Copyright (c) 2002-2021, City of Paris
 * All rights reserved.
 *
 * Redistribution and use in source and binary forms, with or without
 * modification, are permitted provided that the following conditions
 * are met:
 *
 *  1. Redistributions of source code must retain the above copyright notice
 *     and the following disclaimer.
 *
 *  2. Redistributions in binary form must reproduce the above copyright notice
 *     and the following disclaimer in the documentation and/or other materials
 *     provided with the distribution.
 *
 *  3. Neither the name of 'Mairie de Paris' nor 'Lutece' nor the names of its
 *     contributors may be used to endorse or promote products derived from
 *     this software without specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS"
 * AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE
 * IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE
 * ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDERS OR CONTRIBUTORS BE
 * LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR
 * CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF
 * SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS
 * INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN
 * CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE)
 * ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE
 * POSSIBILITY OF SUCH DAMAGE.
 *
 * License 1.0
 */
package fr.paris.lutece.plugins.genericalert.service;

import java.sql.Timestamp;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Comparator;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import jakarta.enterprise.context.Dependent;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.inject.Named;
import jakarta.servlet.http.HttpServletRequest;

import org.apache.commons.lang3.StringUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import fr.paris.lutece.plugins.appointment.business.appointment.Appointment;
import fr.paris.lutece.plugins.appointment.business.localization.Localization;
import fr.paris.lutece.plugins.appointment.business.user.User;
import fr.paris.lutece.plugins.appointment.service.AppointmentResponseService;
import fr.paris.lutece.plugins.appointment.service.AppointmentService;
import fr.paris.lutece.plugins.appointment.service.FormService;
import fr.paris.lutece.plugins.appointment.service.LocalizationService;
import fr.paris.lutece.plugins.appointment.service.UserService;
import fr.paris.lutece.plugins.appointment.service.entrytype.EntryTypePhone;
import fr.paris.lutece.plugins.appointment.service.event.AppointmentEvent;
import fr.paris.lutece.plugins.appointment.service.event.AppointmentEvents;
import fr.paris.lutece.plugins.appointment.web.AppointmentApp;
import fr.paris.lutece.plugins.appointment.web.dto.AppointmentDTO;
import fr.paris.lutece.plugins.genericalert.business.ReminderAppointment;
import fr.paris.lutece.plugins.genericalert.business.TaskNotifyReminderConfig;
import fr.paris.lutece.plugins.genericalert.business.TaskNotifyReminderConfigHome;
import fr.paris.lutece.plugins.genericattributes.business.Entry;
import fr.paris.lutece.plugins.genericattributes.business.EntryFilter;
import fr.paris.lutece.plugins.genericattributes.business.EntryHome;
import fr.paris.lutece.plugins.genericattributes.business.Response;
import fr.paris.lutece.plugins.genericattributes.business.ResponseHome;
import fr.paris.lutece.plugins.genericattributes.service.entrytype.EntryTypeServiceManager;
import fr.paris.lutece.plugins.genericattributes.service.entrytype.IEntryTypeService;
import fr.paris.lutece.plugins.workflow.utils.WorkflowUtils;
import fr.paris.lutece.plugins.workflowcore.business.action.Action;
import fr.paris.lutece.plugins.workflowcore.business.resource.ResourceHistory;
import fr.paris.lutece.plugins.workflowcore.business.resource.ResourceWorkflow;
import fr.paris.lutece.plugins.workflowcore.business.state.State;
import fr.paris.lutece.plugins.workflowcore.exception.ResourceWorkflowLockedException;
import fr.paris.lutece.plugins.workflowcore.service.action.IActionService;
import fr.paris.lutece.plugins.workflowcore.service.config.ITaskConfigService;
import fr.paris.lutece.plugins.workflowcore.service.resource.IResourceHistoryService;
import fr.paris.lutece.plugins.workflowcore.service.resource.IResourceWorkflowService;
import fr.paris.lutece.plugins.workflowcore.service.state.IStateService;
import fr.paris.lutece.plugins.workflowcore.service.task.ITask;
import fr.paris.lutece.plugins.workflowcore.service.task.ITaskService;
import fr.paris.lutece.plugins.workflowcore.service.task.SimpleTask;
import fr.paris.lutece.plugins.workflowcore.service.workflow.IWorkflowService;
import fr.paris.lutece.portal.service.event.EventAction;
import fr.paris.lutece.portal.service.event.Type;
import fr.paris.lutece.portal.service.i18n.I18nService;
import fr.paris.lutece.portal.service.mail.MailService;
import fr.paris.lutece.portal.service.util.AppPropertiesService;
import fr.paris.lutece.portal.service.util.RepeatedErrorLog;
import fr.paris.lutece.portal.web.l10n.LocaleService;

/**
 * Task notify appointment
 * 
 * @author Mairie de Paris
 *
 */
@Dependent
@Named( "genericalert.taskNotifyReminder" )
public class TaskNotifyReminder extends SimpleTask
{
    private static final Logger LOGGER = LogManager.getLogger( );

    // mark
    private static final String MARK_FIRST_NAME = "${firstName}";
    private static final String MARK_LAST_NAME = "${lastName}";
    private static final String MARK_DATE_APP = "${date_appointment}";
    private static final String MARK_TIME_APP = "${time_appointment}";
    private static final String MARK_LOCALIZATION = "${localisation}";
    private static final String MARK_CANCEL_APP = "${url_cancel}";
    private static final String DEFAULT_PREFIX_SENDER = "@contact-everyone.fr";
    private static final String TASK_BEAN_NAME = "genericalert.taskNotifyReminder";
    private static final String MARK_REGEX_SMS = "^(06|07)[0-9]{8}$";
    private static final String USER_AUTO = "auto";
    private static final String MARK_DURATION_LIMIT = "daemon.reminder.interval";

    // properties
    private static final String PROPERTY_MAIL_SENDER_NAME = "genericalert.task_notify_reminder.mailSenderName";
    private static final String PROPERTY_SENDER_SMS = "genericalert.senderSms";
    private static final String PROPERTY_PREFIX_SMS_SENDER = "genericalert.prefixSenderSms";

    private static final String MESSAGE_MARK_DESCRIPTION = "genericalert.task_notify_reminder.description";

    public static final String FORMAT_TIME = "HH:mm";

    /** The order of the reminders of an appointment: the furthest from the appointment first, then the rank */
    private static final Comparator<ReminderAppointment> SENDING_ORDER = Comparator.comparingInt( ReminderAppointment::getTimeToAlert ).reversed( )
            .thenComparingInt( ReminderAppointment::getRank );

    // service
    @Inject
    private IStateService _stateService;

    @Inject
    @Named( TaskNotifyReminderConfigService.BEAN_SERVICE )
    private ITaskConfigService _taskNotifyReminderConfigService;

    @Inject
    private IActionService _actionService;

    @Inject
    private ITaskService _taskService;

    @Inject
    private IResourceHistoryService _resourceHistoryService;

    @Inject
    private IResourceWorkflowService _resourceWorkflowService;

    @Inject
    private IWorkflowService _workflowService;

    @Inject
    @Type( EventAction.UPDATE )
    private Event<AppointmentEvent> _appointmentUpdatedEvent;

    /**
     * Does nothing: the reminders are sent by the daemon, the task only records them in the workflow history.
     * 
     * @param nIdResourceHistory
     *            the resource history id
     * @param request
     *            the request
     * @param locale
     *            the locale
     */
    @Override
    public void processTask( int nIdResourceHistory, HttpServletRequest request, Locale locale )
    {
    }

    /**
     * Find the reminder task of an action.
     * 
     * @param nIdAction
     *            the action id
     * @return the reminder task of the action, or null if the action has none
     */
    public ITask findReminderTask( int nIdAction )
    {
        return _taskService.getListTaskByIdAction( nIdAction, Locale.getDefault( ) ).stream( )
                .filter( t -> t.getTaskType( ) != null && TASK_BEAN_NAME.equals( t.getTaskType( ).getBeanName( ) ) ).reduce( ( first, last ) -> last )
                .orElse( null );
    }

    /**
     * Send the reminders of a task due for an appointment.
     * 
     * @param nIdResource
     *            the appointment id
     * @param strResourceType
     *            the resource type
     * @param task
     *            the reminder task of the action
     * @param nIdAction
     *            the action id
     * @param nIdWorkflow
     *            the workflow id
     */
    public void sendReminder( int nIdResource, String strResourceType, ITask task, int nIdAction, int nIdWorkflow )
    {
        sendReminder( nIdResource, strResourceType, task, nIdAction, nIdWorkflow, new ReminderResult( ) );
    }

    /**
     * Sends the reminders of an appointment that are due.
     * <p>
     * A reminder is recorded on the appointment before it is sent, so that neither a failure after the sending nor two runs at the same time send it twice;
     * the record is removed when nothing could be sent. Limits: a stop of the server between the record and the sending loses this reminder, and "sent"
     * means put in the mail queue of the core, not received by the user.
     * </p>
     * <p>
     * The furthest reminder from the appointment goes first, then the smallest rank for the same number of days. Only the reminders that come after the last
     * one recorded are sent, so each of them is sent once; all of them are when none is recorded, or when the one recorded is no longer configured.
     * </p>
     *
     * @param nIdResource
     *            the id of the appointment
     * @param strResourceType
     *            the resource type
     * @param task
     *            the reminder task
     * @param nIdAction
     *            the id of the action
     * @param nIdWorkflow
     *            the id of the workflow
     * @param result
     *            the counts of the run, completed by this method
     */
    public void sendReminder( int nIdResource, String strResourceType, ITask task, int nIdAction, int nIdWorkflow, ReminderResult result )
    {
        if ( task != null )
        {
            Action action = _actionService.findByPrimaryKey( nIdAction );
            TaskNotifyReminderConfig config = null;
            Date date = new Date( );
            Calendar calendar = new GregorianCalendar( );
            calendar.setTime( date );
            Timestamp timestampDay = new Timestamp( calendar.getTimeInMillis( ) );
            AppointmentDTO appointment = AppointmentService.buildAppointmentDTOFromIdAppointment( nIdResource );

            if ( appointment != null )
            {
                config = TaskNotifyReminderConfigHome.findByIdForm( task.getId( ), appointment.getIdForm( ) );
            }

            if ( config != null )
            {
                for ( int stateBefore : action.getListIdStateBefore( ) ) { 
                    List<ReminderAppointment> listReminders = new ArrayList<>( );
                    if ( FormService.findFormLightByPrimaryKey( appointment.getIdForm( ) ).getIsActive( ) )
                    {
                        Timestamp timeStartDate = Timestamp.valueOf( appointment.getStartingDateTime( ) );
                        State stateAppointment = _stateService.findByResource( appointment.getIdAppointment( ), Appointment.APPOINTMENT_RESOURCE_TYPE,
                                nIdWorkflow );
                        if ( timeStartDate.getTime( ) > timestampDay.getTime( ) && stateAppointment != null && stateAppointment.getId( ) == stateBefore )
                        {
                            long minutes = Math.abs( TimeUnit.MILLISECONDS.toMinutes( timestampDay.getTime( ) - timeStartDate.getTime( ) ) );
                            listReminders = getReminders( config );

                            for ( ReminderAppointment reminder : listReminders )
                            {
                                sendReminder( appointment, reminder, timeStartDate, minutes, nIdWorkflow, config, strResourceType, nIdAction, result );
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * Sends a reminder of an appointment when it is due: everything is prepared, then the reminder is recorded, then it is sent, then the state of the
     * appointment is changed. A text that cannot be built stops before the record.
     * <p>
     * The reminder stays recorded as soon as one message is sent: when only one of the e-mail and the SMS fails, it is not tried again.
     * </p>
     * 
     * @param appointment
     *            the appointment
     * @param reminder
     *            the reminder
     * @param startAppointment
     *            startAppointment date of start appointment
     * @param nDiffMin
     *            diffrence time in minutes
     * @param nIdWorkflow
     *            the id of the workflow
     * @param config
     *            the task config
     * @param strResourceType
     *            the resource type
     * @param nIdAction
     *            the id of the action
     * @param result
     *            the counts of the run
     */
    private void sendReminder( AppointmentDTO appointment, ReminderAppointment reminder, Date startAppointment, long nDiffMin, int nIdWorkflow,
            TaskNotifyReminderConfig config, String strResourceType, int nIdAction, ReminderResult result )
    {
        int nInterval = Integer.parseInt( AppPropertiesService.getProperty( MARK_DURATION_LIMIT ) );

        long nMinTime = ( reminder.getTimeToAlert( ) * 60 * 24 ) - nInterval;
        long nMaxTime = ( reminder.getTimeToAlert( ) * 60 * 24 ) + nInterval;

        if ( nDiffMin > nMaxTime || nDiffMin < nMinTime )
        {
            return;
        }
        // The DTO does not carry the notification of the appointment: read the stored appointment
        Appointment storedAppointment = AppointmentService.findAppointmentById( appointment.getIdAppointment( ) );
        if ( storedAppointment == null || !isAfterLastReminder( reminder, storedAppointment.getNotification( ), config ) )
        {
            return;
        }

        String strEmailText = reminder.getEmailAlertMessage( );
        String strSmsText = reminder.getSmsAlertMessage( );
        if ( StringUtils.isNotEmpty( strEmailText ) )
        {
            strEmailText = getMessageAppointment( strEmailText, appointment );
        }
        if ( StringUtils.isNotEmpty( strSmsText ) )
        {
            strSmsText = getMessageAppointment( strSmsText, appointment );
        }
        String strSenderMail = MailService.getNoReplyEmail( );
        String strSenderName = I18nService.getLocalizedString( PROPERTY_MAIL_SENDER_NAME, LocaleService.getDefault( ) );
        String strSenderSms = StringUtils.defaultIfBlank( AppPropertiesService.getProperty( PROPERTY_SENDER_SMS ), strSenderMail );
        String strEmail = getEmailRecipient( appointment, reminder, result );
        String strSmsRecipient = getSmsRecipient( appointment, reminder, result );
        if ( strEmail == null && strSmsRecipient == null )
        {
            return;
        }

        int nPreviousRank = storedAppointment.getNotification( );
        if ( !recordReminder( appointment.getIdAppointment( ), nPreviousRank, reminder.getRank( ), result ) )
        {
            return;
        }

        boolean bNotified = false;
        try
        {
            if ( strEmail != null )
            {
                try
                {
                    MailService.sendMailHtml( strEmail, reminder.getEmailCc( ), StringUtils.EMPTY, strSenderName, strSenderMail, reminder.getAlertSubject( ),
                            strEmailText );
                    bNotified = true;
                    result.sentByEmail( );
                }
                catch( Exception e )
                {
                    result.failed( );
                    // The message of the exception may hold the address of the user
                    LOGGER.error( "The reminder of the appointment {} was not sent by e-mail: {}", appointment.getIdAppointment( ), RepeatedErrorLog.describe( e ) );
                }
            }
            if ( strSmsRecipient != null )
            {
                try
                {
                    MailService.sendMailHtml( strSmsRecipient, strSenderName, strSenderSms, reminder.getAlertSubject( ), strSmsText );
                    bNotified = true;
                    result.sentBySms( );
                }
                catch( Exception e )
                {
                    result.failed( );
                    // The message of the exception may hold the phone number of the user
                    LOGGER.error( "The reminder of the appointment {} was not sent by SMS: {}", appointment.getIdAppointment( ), RepeatedErrorLog.describe( e ) );
                }
            }
        }
        finally
        {
            // Also when an error goes through: the reminder is tried again at the next run
            if ( !bNotified )
            {
                removeReminderRecord( appointment.getIdAppointment( ), nPreviousRank, reminder.getRank( ) );
            }
        }

        if ( bNotified )
        {
            try
            {
                doChangeState( config, reminder, nIdWorkflow, appointment );
            }
            catch( Exception e )
            {
                result.failed( );
                LOGGER.error( "The reminder {} of the appointment {} was sent, but the state of the appointment was not changed: the reminder is not sent again",
                        reminder.getRank( ), appointment.getIdAppointment( ), RepeatedErrorLog.withoutMessages( e ) );
            }
            // After the change of the state, which the index of the appointments holds; also when it failed, as a part of it may be written
            AppointmentEvents.fireAfterCommit( _appointmentUpdatedEvent, new AppointmentEvent( appointment.getIdAppointment( ) ) );
        }
    }

    /**
     * Gives the reminders of a form in the order in which they are sent
     * 
     * @param config
     *            the task config
     * @return the reminders, empty when there is none
     */
    private static List<ReminderAppointment> getReminders( TaskNotifyReminderConfig config )
    {
        // Only the reminders of the configured number: a row of a higher rank may remain from an older configuration
        int nNbAlerts = config.getNbAlerts( );
        return nNbAlerts <= 0 ? List.of( )
                : config.getListReminderAppointment( ).stream( ).filter( r -> r.getRank( ) <= nNbAlerts ).sorted( SENDING_ORDER ).toList( );
    }

    /**
     * Tells whether a reminder comes after the last one recorded on the appointment
     * 
     * @param reminder
     *            the reminder
     * @param nLastRank
     *            the rank recorded on the appointment, 0 for none
     * @param config
     *            the task config
     * @return true if the reminder comes after, if no reminder is recorded or if the one recorded is no longer configured
     */
    private static boolean isAfterLastReminder( ReminderAppointment reminder, int nLastRank, TaskNotifyReminderConfig config )
    {
        return getReminders( config ).stream( ).filter( last -> last.getRank( ) == nLastRank ).findFirst( )
                .map( last -> SENDING_ORDER.compare( reminder, last ) > 0 ).orElse( true );
    }

    /**
     * Records a reminder on its appointment before it is sent
     * 
     * @param nIdAppointment
     *            the id of the appointment
     * @param nPreviousRank
     *            the rank of the last reminder read on the appointment
     * @param nRank
     *            the rank of the reminder
     * @param result
     *            the counts of the run
     * @return true if the reminder is recorded and is to be sent, false if another run recorded it, if the appointment was cancelled or on an error
     */
    private boolean recordReminder( int nIdAppointment, int nPreviousRank, int nRank, ReminderResult result )
    {
        try
        {
            if ( AppointmentService.updateNotification( nIdAppointment, nPreviousRank, nRank ) )
            {
                return true;
            }
            LOGGER.debug( "The reminder {} of the appointment {} is not sent: another run recorded a reminder, or the appointment is cancelled", nRank, nIdAppointment );
        }
        catch( Exception e )
        {
            result.failed( );
            LOGGER.error( "The reminder {} of the appointment {} could not be recorded: it is not sent, new try at the next run while the appointment is in the period of the reminder",
                    nRank, nIdAppointment, RepeatedErrorLog.withoutMessages( e ) );
        }
        return false;
    }

    /**
     * Removes the record of a reminder that was not sent. The failure of the sending is already counted: an error is only logged.
     * 
     * @param nIdAppointment
     *            the id of the appointment
     * @param nPreviousRank
     *            the rank to give back to the appointment
     * @param nRank
     *            the rank of the reminder
     */
    private void removeReminderRecord( int nIdAppointment, int nPreviousRank, int nRank )
    {
        try
        {
            if ( !AppointmentService.updateNotification( nIdAppointment, nRank, nPreviousRank ) )
            {
                LOGGER.debug( "The record of the reminder {} of the appointment {} is not removed: another run changed it, or the appointment is cancelled", nRank,
                        nIdAppointment );
            }
        }
        catch( Exception e )
        {
            LOGGER.error( "The reminder {} of the appointment {} was not sent and its record could not be removed: it will not be sent", nRank, nIdAppointment,
                    RepeatedErrorLog.withoutMessages( e ) );
        }
    }

    /**
     * Get the address a reminder is sent to by e-mail
     * 
     * @param appointment
     *            the appointment
     * @param reminder
     *            the reminder
     * @param result
     *            the counts of the run
     * @return the address, or null if the reminder is not sent by e-mail
     */
    private String getEmailRecipient( AppointmentDTO appointment, ReminderAppointment reminder, ReminderResult result )
    {
        if ( !reminder.isEmailNotify( ) )
        {
            return null;
        }
        String strEmail = UserService.findUserById( appointment.getIdUser( ) ).getEmail( );
        if ( StringUtils.isEmpty( strEmail ) )
        {
            result.skipped( );
            LOGGER.debug( "The reminder {} of the appointment {} is not sent by e-mail: the user has no address", reminder.getRank( ), appointment.getIdAppointment( ) );
            return null;
        }
        return strEmail;
    }

    /**
     * Get the address a reminder is sent to by SMS
     * 
     * @param appointment
     *            the appointment
     * @param reminder
     *            the reminder
     * @param result
     *            the counts of the run
     * @return the phone number followed by the domain of the SMS service, or null if the reminder is not sent by SMS
     */
    private String getSmsRecipient( AppointmentDTO appointment, ReminderAppointment reminder, ReminderResult result )
    {
        if ( !reminder.isSmsNotify( ) || reminder.getNumberPhone( ) == null )
        {
            return null;
        }
        String strPhoneNumber = getSmsFromAppointment( appointment, reminder );
        if ( !strPhoneNumber.matches( MARK_REGEX_SMS ) )
        {
            result.skipped( );
            LOGGER.debug( "The reminder {} of the appointment {} is not sent by SMS: no valid phone number", reminder.getRank( ), appointment.getIdAppointment( ) );
            return null;
        }
        return strPhoneNumber + StringUtils.defaultIfBlank( AppPropertiesService.getProperty( PROPERTY_PREFIX_SMS_SENDER ), DEFAULT_PREFIX_SENDER );
    }

    /**
     * Get sms number
     * 
     * @param appointment
     *            the appointment
     * @param reminder
     *            the reminder task
     * @return the sms number
     */
    private String getSmsFromAppointment( AppointmentDTO appointment, ReminderAppointment reminder )
    {
        String strPhoneNumber = StringUtils.EMPTY;
        EntryFilter entryFilter = new EntryFilter( );
        entryFilter.setIdResource( appointment.getIdForm( ) );

        List<Integer> listIdResponse = AppointmentResponseService.findListIdResponse( appointment.getIdAppointment( ) );
        List<Response> listResponses = new ArrayList<>( listIdResponse.size( ) );
        for ( int nIdResponse : listIdResponse )
        {
            Response response = ResponseHome.findByPrimaryKey( nIdResponse );
            if ( response != null )
            {
                listResponses.add( response );
            }
        }

        List<Entry> listEntries = EntryHome.getEntryList( entryFilter );
        for ( Entry entry : listEntries )
        {
            IEntryTypeService entryTypeService = EntryTypeServiceManager.getEntryTypeService( entry );

            if ( entryTypeService instanceof EntryTypePhone )
            {
                for ( Response response : listResponses )
                {
                    if ( ( response.getEntry( ).getIdEntry( ) == entry.getIdEntry( ) ) && StringUtils.isNotBlank( response.getResponseValue( ) )
                            && entry.getTitle( ).equals( reminder.getNumberPhone( ) ) )
                    {
                        strPhoneNumber = response.getResponseValue( );

                        break;
                    }
                }

                if ( StringUtils.isNotEmpty( strPhoneNumber ) )
                {
                    break;
                }
            }
        }
        return strPhoneNumber;
    }

    /**
     * Get message text
     * 
     * @param msg
     *            the text message
     * @param appointment
     *            the appointment
     * @return the text message
     */
    private String getMessageAppointment( String msg, AppointmentDTO appointment )
    {
        DateTimeFormatter timeFormatter = DateTimeFormatter.ofPattern( FORMAT_TIME );
        String strText = StringUtils.EMPTY;
        User user = UserService.findUserById( appointment.getIdUser( ) );
        Localization localization = LocalizationService.findLocalizationWithFormId( appointment.getIdForm( ) );
        String strLocation = StringUtils.EMPTY;
        if ( localization != null && localization.getAddress( ) != null )
        {
            strLocation = localization.getAddress( );
        }
        strText = msg.replace( MARK_FIRST_NAME, user.getFirstName( ) );
        strText = strText.replace( MARK_LAST_NAME, user.getLastName( ) );
        strText = strText.replace( MARK_DATE_APP, appointment.getDateOfTheAppointment( ) );
        strText = strText.replace( MARK_TIME_APP, appointment.getStartingDateTime( ).format( timeFormatter ) );
        strText = strText.replace( MARK_LOCALIZATION, strLocation );
        strText = strText.replace( MARK_CANCEL_APP, AppointmentApp.getCancelAppointmentUrl( appointment ) );

        return strText;
    }

    /**
     * 
     * @param config
     *            the config task
     * @param reminder
     *            the reminder task
     * @param form
     *            the appointment form
     * @param appointment
     *            the appointment
     */
    private void doChangeState( TaskNotifyReminderConfig config, ReminderAppointment reminder, int nIdWorkflow, Appointment appointment )
    {
        Locale locale = I18nService.getDefaultLocale( );
        ITask task = _taskService.findByPrimaryKey( config.getIdTask( ), locale );

        if ( task != null )
        {

            State state = _stateService.findByPrimaryKey( reminder.getIdStateAfter( ) );
            Action action = _actionService.findByPrimaryKey( task.getAction( ).getId( ) );

            if ( ( state != null ) && ( action != null ) )
            {

                // Create Resource History
                ResourceHistory resourceHistory = new ResourceHistory( );
                resourceHistory.setIdResource( appointment.getIdAppointment( ) );
                resourceHistory.setResourceType( Appointment.APPOINTMENT_RESOURCE_TYPE );
                resourceHistory.setAction( action );
                resourceHistory.setWorkFlow( action.getWorkflow( ) );
                resourceHistory.setCreationDate( WorkflowUtils.getCurrentTimestamp( ) );
                resourceHistory.setUserAccessCode( USER_AUTO );
                _resourceHistoryService.create( resourceHistory );

                // Update Resource
                ResourceWorkflow resourceWorkflow = _resourceWorkflowService.findByPrimaryKey( appointment.getIdAppointment( ),
                        Appointment.APPOINTMENT_RESOURCE_TYPE, nIdWorkflow );

                resourceWorkflow.setState( state );
                _resourceWorkflowService.update( resourceWorkflow );
                // Execute the relative tasks of the state in the workflow
                // We use AutomaticReflexiveActions because we don't want to change the state of the resource by executing actions.
                try
                {
                    _workflowService.doProcessAutomaticReflexiveActions( appointment.getIdAppointment( ), Appointment.APPOINTMENT_RESOURCE_TYPE, state.getId( ),
                            null, locale );
                }
                catch( ResourceWorkflowLockedException e )
                {
                    // Another action is in progress on the appointment (user, agent or other instance): the reminder goes on
                    LOGGER.info( "Reflexive actions skipped for the appointment {} after its reminder: {}", appointment.getIdAppointment( ), e.getMessage( ) );
                }
            }
        }
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void doRemoveConfig( )
    {
        _taskNotifyReminderConfigService.remove( this.getId( ) );
    }

    @Override
    public String getTitle( Locale locale )
    {
        return I18nService.getLocalizedString( MESSAGE_MARK_DESCRIPTION, locale );
    }

}
