package com.sahith.incidentplatform.repository;

import com.sahith.incidentplatform.domain.Incident;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IncidentRepository extends JpaRepository<Incident, UUID> {

    List<Incident> findByStatusOrderBySlaDeadlineAsc(Incident.Status status);

    List<Incident> findByAssignedTeamOrderBySlaDeadlineAsc(String assignedTeam);

    List<Incident> findByStatusInOrderBySlaDeadlineAsc(Collection<Incident.Status> statuses);

    List<Incident> findAllByOrderBySlaDeadlineAsc();
}
