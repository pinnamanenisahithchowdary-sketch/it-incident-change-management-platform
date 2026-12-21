package com.sahith.incidentplatform.repository;

import com.sahith.incidentplatform.domain.ChangeRequest;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ChangeRequestRepository extends JpaRepository<ChangeRequest, UUID> {

    List<ChangeRequest> findByStatusOrderByCreatedAtDesc(ChangeRequest.Status status);

    List<ChangeRequest> findByServiceNameAndStatusIn(
            String serviceName, Collection<ChangeRequest.Status> statuses);

    List<ChangeRequest> findAllByOrderByCreatedAtDesc();
}
