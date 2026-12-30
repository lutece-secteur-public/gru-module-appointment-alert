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

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import fr.paris.lutece.plugins.appointment.business.appointment.Appointment;
import fr.paris.lutece.plugins.appointment.business.appointment.AppointmentDAO;
import fr.paris.lutece.plugins.appointment.business.user.User;
import fr.paris.lutece.plugins.appointment.business.user.UserDAO;
import fr.paris.lutece.plugins.appointment.service.event.AppointmentEvent;
import fr.paris.lutece.plugins.workflow.business.resource.ResourceWorkflowDAO;
import fr.paris.lutece.plugins.workflowcore.business.resource.ResourceWorkflow;
import fr.paris.lutece.plugins.workflowcore.service.resource.IResourceWorkflowService;
import fr.paris.lutece.portal.service.daemon.DaemonEntry;
import fr.paris.lutece.portal.service.daemon.IDaemonScheduler;
import fr.paris.lutece.portal.service.mail.IMailQueue;
import fr.paris.lutece.portal.service.mail.MailItem;
import fr.paris.lutece.portal.service.plugin.Plugin;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.ObservesAsync;
import jakarta.enterprise.inject.Alternative;
import jakarta.inject.Inject;

/**
 * The beans that replace the ones of the core and of the plugins in the tests of the reminders: they are the same as the originals, plus a failure or an
 * action at a chosen moment
 */
public final class ReminderTestBeans
{
    static final String SMS_DOMAIN = "@contact-everyone.fr";
    static final long EVENT_MILLIS = 700;

    private ReminderTestBeans( )
    {
    }

    /** Back to the behaviour of the originals */
    static void reset( )
    {
        MailQueue.SENT.clear( );
        MailQueue._bFail = false;
        MailQueue._bFailSms = false;
        MailQueue._bFailEmail = false;
        AppointmentStore._bFailWrite = false;
        AppointmentStore._bFailRemoval = false;
        AppointmentStore._afterStoredRead = null;
        UserStore._bWithoutName = false;
        StateStore._bFail = false;
        StateStore._lDelay = 0;
        Observer.STATES.clear( );
    }

    /** The daemons: none runs, the mail queue only needs one to call */
    @Alternative
    @Priority( 100 )
    @ApplicationScoped
    public static class NoDaemon implements IDaemonScheduler
    {
        @Override
        public boolean enqueue( DaemonEntry entry, long nDelay, TimeUnit unit )
        {
            return true;
        }

        @Override
        public void schedule( DaemonEntry entry, long nInitialDelay, TimeUnit unit )
        {
            // no daemon in these tests
        }

        @Override
        public void unSchedule( DaemonEntry entry )
        {
            // no daemon in these tests
        }

        @Override
        public void shutdown( )
        {
            // no daemon in these tests
        }
    }

    /** The mail queue: keeps the mails or refuses them */
    @Alternative
    @Priority( 100 )
    @ApplicationScoped
    public static class MailQueue implements IMailQueue
    {
        static final List<MailItem> SENT = new CopyOnWriteArrayList<>( );
        static volatile boolean _bFail;
        static volatile boolean _bFailSms;
        static volatile boolean _bFailEmail;

        @Override
        public MailItem consume( )
        {
            return null;
        }

        @Override
        public void send( MailItem item )
        {
            if ( _bFail || ( item.getRecipientsTo( ).endsWith( SMS_DOMAIN ) ? _bFailSms : _bFailEmail ) )
            {
                throw new IllegalStateException( "queue refused " + item.getRecipientsTo( ) );
            }
            SENT.add( item );
        }

        @Override
        public int size( )
        {
            return 0;
        }
    }

    /** The appointments: an action after the read that precedes the sending, or a failure of the writings */
    @Alternative
    @Priority( 100 )
    @ApplicationScoped
    public static class AppointmentStore extends AppointmentDAO
    {
        // The first read builds the DTO of the appointment, the second one gives the notification
        private static final int STORED_READ = 2;
        static final ThreadLocal<Integer> READS = ThreadLocal.withInitial( ( ) -> 0 );
        static volatile boolean _bFailWrite;
        static volatile boolean _bFailRemoval;
        static volatile Runnable _afterStoredRead;

        @Override
        public Appointment select( int nIdAppointment, Plugin plugin )
        {
            Appointment appointment = super.select( nIdAppointment, plugin );
            READS.set( READS.get( ) + 1 );
            if ( _afterStoredRead != null && READS.get( ) == STORED_READ )
            {
                _afterStoredRead.run( );
            }
            return appointment;
        }

        @Override
        public void update( Appointment appointment, Plugin plugin )
        {
            failIf( _bFailWrite );
            super.update( appointment, plugin );
        }

        @Override
        public int updateNotification( int nIdAppointment, int nOldNotification, int nNewNotification, Plugin plugin )
        {
            failIf( _bFailWrite || ( _bFailRemoval && nNewNotification == 0 ) );
            return super.updateNotification( nIdAppointment, nOldNotification, nNewNotification, plugin );
        }

        private static void failIf( boolean bFail )
        {
            if ( bFail )
            {
                throw new IllegalStateException( "database refused canary" );
            }
        }
    }

    /** The users: a text with the name of the user cannot be built */
    @Alternative
    @Priority( 100 )
    @ApplicationScoped
    public static class UserStore extends UserDAO
    {
        static volatile boolean _bWithoutName;

        @Override
        public User select( int nIdUser, Plugin plugin )
        {
            User user = super.select( nIdUser, plugin );
            if ( _bWithoutName && user != null )
            {
                user.setFirstName( null );
            }
            return user;
        }
    }

    /** The states of the appointments: a slow or failed change */
    @Alternative
    @Priority( 100 )
    @ApplicationScoped
    public static class StateStore extends ResourceWorkflowDAO
    {
        static volatile boolean _bFail;
        static volatile long _lDelay;

        @Override
        public void store( ResourceWorkflow resourceWorkflow )
        {
            if ( _bFail )
            {
                throw new IllegalStateException( "state refused canary" );
            }
            if ( _lDelay > 0 )
            {
                try
                {
                    Thread.sleep( _lDelay );
                }
                catch( InterruptedException e )
                {
                    Thread.currentThread( ).interrupt( );
                }
            }
            super.store( resourceWorkflow );
        }
    }

    /** Notes the state of the appointment read when its event is received, as the index of the appointments does */
    @ApplicationScoped
    public static class Observer
    {
        static final List<Integer> STATES = new CopyOnWriteArrayList<>( );
        static volatile int _nIdWorkflow;

        @Inject
        private IResourceWorkflowService _resourceWorkflowService;

        public void onAppointment( @ObservesAsync AppointmentEvent event )
        {
            ResourceWorkflow resource = _resourceWorkflowService.findByPrimaryKey( event.getIdAppointment( ), Appointment.APPOINTMENT_RESOURCE_TYPE, _nIdWorkflow );
            STATES.add( resource == null ? 0 : resource.getState( ).getId( ) );
        }
    }
}
