/*
 * Copyright (c) 2002-2026, City of Paris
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

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

import fr.paris.lutece.plugins.appointment.business.appointment.Appointment;
import fr.paris.lutece.plugins.appointment.business.appointment.AppointmentHome;
import fr.paris.lutece.plugins.appointment.business.appointment.AppointmentSlot;
import fr.paris.lutece.plugins.appointment.business.form.Form;
import fr.paris.lutece.plugins.appointment.business.form.FormHome;
import fr.paris.lutece.plugins.appointment.business.slot.Slot;
import fr.paris.lutece.plugins.appointment.business.slot.SlotHome;
import fr.paris.lutece.plugins.appointment.business.user.User;
import fr.paris.lutece.plugins.appointment.business.user.UserHome;
import fr.paris.lutece.plugins.appointment.service.AppointmentService;
import fr.paris.lutece.plugins.genericalert.business.ReminderAppointment;
import fr.paris.lutece.plugins.genericalert.business.TaskNotifyReminderConfig;
import fr.paris.lutece.plugins.genericalert.business.TaskNotifyReminderConfigHome;
import fr.paris.lutece.plugins.workflow.utils.WorkflowUtils;
import fr.paris.lutece.plugins.workflowcore.business.action.Action;
import fr.paris.lutece.plugins.workflowcore.business.icon.IIconDAO;
import fr.paris.lutece.plugins.workflowcore.business.icon.Icon;
import fr.paris.lutece.plugins.workflowcore.business.resource.ResourceWorkflow;
import fr.paris.lutece.plugins.workflowcore.business.state.IStateDAO;
import fr.paris.lutece.plugins.workflowcore.business.state.State;
import fr.paris.lutece.plugins.workflowcore.business.task.ITaskType;
import fr.paris.lutece.plugins.workflowcore.business.workflow.IWorkflowDAO;
import fr.paris.lutece.plugins.workflowcore.business.workflow.Workflow;
import fr.paris.lutece.plugins.workflowcore.service.action.IActionService;
import fr.paris.lutece.plugins.workflowcore.service.resource.IResourceHistoryService;
import fr.paris.lutece.plugins.workflowcore.service.resource.IResourceWorkflowService;
import fr.paris.lutece.plugins.workflowcore.service.task.ITaskService;
import fr.paris.lutece.portal.service.daemon.AppDaemonService;
import fr.paris.lutece.test.LuteceTestCase;
import jakarta.inject.Inject;
import jakarta.inject.Named;

/**
 * An appointment in one day, in the state "booked" of a workflow whose task sends a reminder one day before and gives the state "reminded"
 */
abstract class AbstractReminderTest extends LuteceTestCase
{
    static final String EMAIL = "reminder@example.org";

    @Inject
    @Named( "genericalert.taskNotifyReminder" )
    TaskNotifyReminder _task;
    @Inject
    @Named( "genericalert.taskTypeNotifyReminder" )
    private ITaskType _taskType;
    @Inject
    private ITaskService _taskService;
    @Inject
    private IActionService _actionService;
    @Inject
    IResourceWorkflowService _resourceWorkflowService;
    @Inject
    private IResourceHistoryService _resourceHistoryService;
    @Inject
    private IStateDAO _stateDAO;
    @Inject
    private IWorkflowDAO _workflowDAO;
    @Inject
    private IIconDAO _iconDAO;

    private Icon _icon;
    private Workflow _workflow;
    private Action _action;
    State _stateBooked;
    State _stateReminded;
    Form _form;
    private User _user;
    Slot _slot;
    int _nIdAppointment;
    private ResourceWorkflow _resource;

    @BeforeEach
    public void createAppointment( )
    {
        AppDaemonService.init( );
        ReminderTestBeans.reset( );
        _icon = new Icon( );
        _icon.setName( "icon" );
        _iconDAO.insert( _icon );
        _workflow = new Workflow( );
        _workflow.setName( "reminder" );
        _workflow.setDescription( "reminder" );
        _workflow.setCreationDate( WorkflowUtils.getCurrentTimestamp( ) );
        _workflow.setEnabled( true );
        _workflow.setWorkgroup( "all" );
        _workflowDAO.insert( _workflow );
        ReminderTestBeans.Observer._nIdWorkflow = _workflow.getId( );
        _stateBooked = newState( "booked" );
        _stateReminded = newState( "reminded" );

        _action = new Action( );
        _action.setName( "reminder" );
        _action.setDescription( "reminder" );
        _action.setIcon( _icon );
        _action.setListIdStateBefore( List.of( _stateBooked.getId( ) ) );
        _action.setStateAfter( _stateBooked );
        _action.setWorkflow( _workflow );
        _action.setAutomaticReflexiveAction( true );
        _actionService.create( _action );
        _task.setTaskType( _taskType );
        _task.setAction( _action );
        _taskService.create( _task );

        _form = new Form( );
        _form.setTitle( "reminder" );
        _form.setDescription( "reminder" );
        _form.setIsActive( true );
        _form.setIdWorkflow( _workflow.getId( ) );
        FormHome.create( _form );
        _user = new User( );
        _user.setFirstName( "Jean" );
        _user.setLastName( "Dupont" );
        _user.setEmail( EMAIL );
        UserHome.create( _user );
        _slot = newSlot( 5 );

        AppointmentSlot appointmentSlot = new AppointmentSlot( );
        appointmentSlot.setIdSlot( _slot.getIdSlot( ) );
        appointmentSlot.setNbPlaces( 1 );
        Appointment appointment = new Appointment( );
        appointment.setReference( "reminder-test" );
        appointment.setNbPlaces( 1 );
        appointment.setIdUser( _user.getIdUser( ) );
        appointment.setListAppointmentSlot( new ArrayList<>( List.of( appointmentSlot ) ) );
        _nIdAppointment = AppointmentHome.create( appointment ).getIdAppointment( );

        _resource = new ResourceWorkflow( );
        _resource.setIdResource( _nIdAppointment );
        _resource.setResourceType( Appointment.APPOINTMENT_RESOURCE_TYPE );
        _resource.setState( _stateBooked );
        _resource.setWorkFlow( _workflow );
        _resource.setExternalParentId( _form.getIdForm( ) );
        _resourceWorkflowService.create( _resource );
    }

    @AfterEach
    public void removeAppointment( )
    {
        ReminderTestBeans.reset( );
        TaskNotifyReminderConfigHome.removeAppointmentReminder( _task.getId( ), _form.getIdForm( ), 0, true );
        TaskNotifyReminderConfigHome.remove( _task.getId( ) );
        _resourceHistoryService.removeByListIdResource( List.of( _nIdAppointment ), Appointment.APPOINTMENT_RESOURCE_TYPE, _workflow.getId( ) );
        _resourceWorkflowService.remove( _resource );
        // the appointment, its answers and its user
        AppointmentService.deleteAppointment( _nIdAppointment );
        SlotHome.deleteByIdForm( _form.getIdForm( ) );
        FormHome.delete( _form.getIdForm( ) );
        _taskService.remove( _task.getId( ) );
        _actionService.remove( _action.getId( ) );
        _stateDAO.delete( _stateBooked.getId( ) );
        _stateDAO.delete( _stateReminded.getId( ) );
        _workflowDAO.delete( _workflow.getId( ) );
        _iconDAO.delete( _icon.getId( ) );
    }

    private State newState( String strName )
    {
        State state = new State( );
        state.setName( strName );
        state.setDescription( strName );
        state.setIcon( _icon );
        state.setInitialState( false );
        state.setRequiredWorkgroupAssigned( false );
        state.setWorkflow( _workflow );
        state.setOrder( 1 );
        _stateDAO.insert( state );
        return state;
    }

    /**
     * Creates a slot in one day and a few minutes, with one place taken out of three
     */
    Slot newSlot( int nMinutes )
    {
        LocalDateTime start = LocalDateTime.now( ).plusDays( 1 ).plusMinutes( nMinutes ).truncatedTo( ChronoUnit.SECONDS );
        Slot slot = new Slot( );
        slot.setIdForm( _form.getIdForm( ) );
        slot.setStartingDateTime( start );
        slot.setEndingDateTime( start.plusMinutes( 30 ) );
        slot.setMaxCapacity( 3 );
        slot.setNbRemainingPlaces( 2 );
        slot.setNbPotentialRemainingPlaces( 2 );
        slot.setNbPlacestaken( 1 );
        slot.setIsOpen( true );
        slot.setIsSpecific( true );
        return SlotHome.create( slot );
    }

    ReminderAppointment newReminder( int nRank, State stateAfter )
    {
        ReminderAppointment reminder = new ReminderAppointment( );
        reminder.setIdTask( _task.getId( ) );
        reminder.setIdForm( _form.getIdForm( ) );
        reminder.setRank( nRank );
        reminder.setTimeToAlert( 1 );
        reminder.setEmailNotify( true );
        reminder.setEmailAlertMessage( "Hello ${firstName}" );
        reminder.setSmsAlertMessage( "" );
        reminder.setAlertSubject( "reminder " + nRank );
        reminder.setIdStateAfter( stateAfter.getId( ) );
        return reminder;
    }

    void configure( ReminderAppointment... reminders )
    {
        TaskNotifyReminderConfig config = new TaskNotifyReminderConfig( );
        config.setIdTask( _task.getId( ) );
        config.setIdForm( _form.getIdForm( ) );
        config.setNbAlerts( reminders.length );
        config.setListReminderAppointment( new ArrayList<>( List.of( reminders ) ) );
        TaskNotifyReminderConfigHome.create( config );
    }

    /**
     * One run of the daemon for the appointment
     */
    ReminderResult run( )
    {
        ReminderResult result = new ReminderResult( );
        ReminderTestBeans.AppointmentStore.READS.set( 0 );
        _task.sendReminder( _nIdAppointment, Appointment.APPOINTMENT_RESOURCE_TYPE, _task, _action.getId( ), _workflow.getId( ), result );
        return result;
    }

    Appointment stored( )
    {
        return AppointmentService.findAppointmentById( _nIdAppointment );
    }

    int currentState( )
    {
        return _resourceWorkflowService.findByPrimaryKey( _nIdAppointment, Appointment.APPOINTMENT_RESOURCE_TYPE, _workflow.getId( ) ).getState( ).getId( );
    }

    List<String> sentSubjects( )
    {
        List<String> listSubjects = new ArrayList<>( );
        ReminderTestBeans.MailQueue.SENT.forEach( item -> listSubjects.add( item.getSubject( ) ) );
        return listSubjects;
    }
}
