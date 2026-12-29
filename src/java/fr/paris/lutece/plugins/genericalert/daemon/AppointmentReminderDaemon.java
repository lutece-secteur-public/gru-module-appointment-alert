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
package fr.paris.lutece.plugins.genericalert.daemon;

import fr.paris.lutece.plugins.genericalert.service.ReminderResult;
import fr.paris.lutece.portal.service.util.RepeatedErrorLog;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.List;

import jakarta.enterprise.inject.spi.CDI;

import fr.paris.lutece.plugins.appointment.business.appointment.Appointment;
import fr.paris.lutece.plugins.genericalert.service.TaskNotifyReminder;
import fr.paris.lutece.plugins.workflowcore.business.action.Action;
import fr.paris.lutece.plugins.workflowcore.business.action.ActionFilter;
import fr.paris.lutece.plugins.workflowcore.business.resource.ResourceWorkflow;
import fr.paris.lutece.plugins.workflowcore.business.resource.ResourceWorkflowFilter;
import fr.paris.lutece.plugins.workflowcore.business.workflow.Workflow;
import fr.paris.lutece.plugins.workflowcore.business.workflow.WorkflowFilter;
import fr.paris.lutece.plugins.workflowcore.service.action.IActionService;
import fr.paris.lutece.plugins.workflowcore.service.resource.IResourceWorkflowService;
import fr.paris.lutece.plugins.workflowcore.service.task.ITask;
import fr.paris.lutece.plugins.workflowcore.service.workflow.IWorkflowService;
import fr.paris.lutece.portal.service.daemon.Daemon;

/**
 *
 * Class Appointment Daemon Reminder To send alert reminder
 */
public class AppointmentReminderDaemon extends Daemon
{
    private static final Logger LOGGER = LogManager.getLogger( );
    private TaskNotifyReminder _taskReminder = CDI.current( ).select( TaskNotifyReminder.class ).get( );
    private IWorkflowService _workflowService = CDI.current( ).select( IWorkflowService.class ).get( );
    private IResourceWorkflowService _resourceWorkflowService = CDI.current( ).select( IResourceWorkflowService.class ).get( );
    private IActionService _actionService = CDI.current( ).select( IActionService.class ).get( );

    @Override
    public void run( )
    {
        WorkflowFilter workflowFilter = new WorkflowFilter( );

        workflowFilter.setIsEnabled( 1 );

        ReminderResult result = new ReminderResult( );
        List<Workflow> listWorkflows = _workflowService.getListWorkflowsByFilter( workflowFilter );

        for ( Workflow workflow : listWorkflows )
        {
            ActionFilter filter = new ActionFilter( );

            filter.setAutomaticReflexiveAction( true );
            filter.setIdWorkflow( workflow.getId( ) );

            List<Action> listAutomaticActions = _actionService.getListActionByFilter( filter );

            for ( Action action : listAutomaticActions )
            {
                ITask task = _taskReminder.findReminderTask( action.getId( ) );

                if ( task == null )
                {
                    continue;
                }

                ResourceWorkflowFilter filt = new ResourceWorkflowFilter( );
                filt.setIdWorkflow( workflow.getId( ) );
                filt.setResourceType( Appointment.APPOINTMENT_RESOURCE_TYPE );

                for( int idStateBefore : action.getListIdStateBefore() )
                {
                    filt.setIdState( idStateBefore );

                    List<ResourceWorkflow> listResource = _resourceWorkflowService.getListResourceWorkflowByFilter( filt );
    
                    for ( ResourceWorkflow resource : listResource )
                    {
                        try
                        {
                            _taskReminder.sendReminder( resource.getIdResource( ), resource.getResourceType( ), task, action.getId( ), workflow.getId( ), result );
    
                        }
                        catch( Exception e )
                        {
    
                            countFailed( );
                            LOGGER.error( "The reminder of the appointment {} failed", resource.getIdResource( ), RepeatedErrorLog.withoutMessages( e ) );
                        }
    
                    }
                }
            }
        }
        countHandled( "reminder(s) sent by e-mail", result.getSentByEmail( ) );
        countHandled( "reminder(s) sent by SMS", result.getSentBySms( ) );
        countHandled( "reminder(s) not sent, no address or phone number", result.getSkipped( ) );
        for ( int i = 0; i < result.getFailed( ); i++ )
        {
            countFailed( );
        }
    }

}
