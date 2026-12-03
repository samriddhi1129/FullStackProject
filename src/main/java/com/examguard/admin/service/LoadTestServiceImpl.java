package com.examguard.admin.service;

import com.examguard.admin.dto.LoadTestSeedRequest;
import com.examguard.admin.dto.LoadTestSeedResponse;
import com.examguard.common.domain.AppUser;
import com.examguard.common.domain.AssignmentRole;
import com.examguard.common.domain.Exam;
import com.examguard.common.domain.ExamAssignment;
import com.examguard.common.domain.ExamSession;
import com.examguard.common.domain.ExamStatus;
import com.examguard.common.domain.Flag;
import com.examguard.common.domain.Role;
import com.examguard.common.error.ApiException;
import com.examguard.common.error.NotFoundException;
import com.examguard.common.repo.AppUserRepository;
import com.examguard.common.repo.ExamAssignmentRepository;
import com.examguard.common.repo.ExamRepository;
import com.examguard.common.repo.ExamSessionRepository;
import com.examguard.common.repo.FlagRepository;
import com.examguard.common.repo.ReviewRepository;
import com.examguard.common.repo.SignalRepository;
import com.examguard.common.security.CurrentUser;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LoadTestServiceImpl implements LoadTestService {

    public static final String CANDIDATE_PREFIX = "load_c";
    public static final String PROCTOR_PREFIX = "load_p";
    public static final String LOAD_TEST_PASSWORD = "load-pass-1";
    private static final String DEFAULT_NOTICE =
        "Synthetic load-test exam. Collects first-party page-integrity signals as advisory cues only.";

    private final ExamRepository examRepository;
    private final AppUserRepository userRepository;
    private final ExamAssignmentRepository assignmentRepository;
    private final ExamSessionRepository sessionRepository;
    private final SignalRepository signalRepository;
    private final FlagRepository flagRepository;
    private final ReviewRepository reviewRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;

    public LoadTestServiceImpl(
        ExamRepository examRepository,
        AppUserRepository userRepository,
        ExamAssignmentRepository assignmentRepository,
        ExamSessionRepository sessionRepository,
        SignalRepository signalRepository,
        FlagRepository flagRepository,
        ReviewRepository reviewRepository,
        PasswordEncoder passwordEncoder,
        AuditService auditService
    ) {
        this.examRepository = examRepository;
        this.userRepository = userRepository;
        this.assignmentRepository = assignmentRepository;
        this.sessionRepository = sessionRepository;
        this.signalRepository = signalRepository;
        this.flagRepository = flagRepository;
        this.reviewRepository = reviewRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
    }

    @Override
    @Transactional
    public LoadTestSeedResponse seedLoadTest(LoadTestSeedRequest request) {
        int candidateCount = request.resolvedSessions();
        int proctorCount = request.resolvedProctors();
        String title = request.resolvedExamTitle();
        Instant now = Instant.now();

        Exam exam = examRepository.findByTitle(title).orElseGet(() -> {
            Exam e = new Exam();
            e.setTitle(title);
            e.setDescription("Seeded synthetic load-test exam (" + candidateCount + " sessions)");
            e.setStatus(ExamStatus.ACTIVE);
            e.setDurationMinutes(120);
            e.setNoticeVersion(1);
            e.setNoticeText(DEFAULT_NOTICE);
            e.setCreatedBy(CurrentUser.id());
            e.setCreatedAt(now);
            return examRepository.save(e);
        });

        if (exam.getStatus() != ExamStatus.ACTIVE) {
            exam.setStatus(ExamStatus.ACTIVE);
            exam = examRepository.save(exam);
        }

        // Reuse one BCrypt hash for all newly seeded load-test accounts to keep 500-user seeding fast.
        String encodedPassword = passwordEncoder.encode(LOAD_TEST_PASSWORD);

        Map<String, AppUser> existingProctors = userRepository.findByUsernameStartingWith(PROCTOR_PREFIX).stream()
            .collect(Collectors.toMap(AppUser::getUsername, Function.identity(), (a, b) -> a, HashMap::new));
        Map<String, AppUser> existingCandidates = userRepository.findByUsernameStartingWith(CANDIDATE_PREFIX).stream()
            .collect(Collectors.toMap(AppUser::getUsername, Function.identity(), (a, b) -> a, HashMap::new));

        List<AppUser> usersToCreate = new ArrayList<>();
        List<AppUser> proctors = new ArrayList<>(proctorCount);
        for (int i = 1; i <= proctorCount; i++) {
            String username = String.format("%s%02d", PROCTOR_PREFIX, i);
            AppUser existing = existingProctors.get(username);
            if (existing == null) {
                existing = new AppUser(username, encodedPassword, "Load Proctor " + i, Role.PROCTOR);
                usersToCreate.add(existing);
            }
            proctors.add(existing);
        }

        List<AppUser> candidates = new ArrayList<>(candidateCount);
        for (int i = 1; i <= candidateCount; i++) {
            String username = String.format("%s%04d", CANDIDATE_PREFIX, i);
            AppUser existing = existingCandidates.get(username);
            if (existing == null) {
                existing = new AppUser(username, encodedPassword, "Load Candidate " + i, Role.CANDIDATE);
                usersToCreate.add(existing);
            }
            candidates.add(existing);
        }

        if (!usersToCreate.isEmpty()) {
            userRepository.saveAll(usersToCreate);
        }

        Set<UUID> alreadyAssigned = new HashSet<>();
        for (ExamAssignment assignment : assignmentRepository.findByExamId(exam.getId())) {
            alreadyAssigned.add(assignment.getUserId());
        }

        List<ExamAssignment> assignmentsToCreate = new ArrayList<>();
        List<String> proctorUsernames = new ArrayList<>(proctorCount);
        for (AppUser p : proctors) {
            proctorUsernames.add(p.getUsername());
            if (alreadyAssigned.add(p.getId())) {
                assignmentsToCreate.add(new ExamAssignment(exam.getId(), p.getId(), AssignmentRole.PROCTOR, now));
            }
        }
        for (AppUser c : candidates) {
            if (alreadyAssigned.add(c.getId())) {
                assignmentsToCreate.add(new ExamAssignment(exam.getId(), c.getId(), AssignmentRole.CANDIDATE, now));
            }
        }

        if (!assignmentsToCreate.isEmpty()) {
            assignmentRepository.saveAll(assignmentsToCreate);
        }

        auditService.record(
            "LOADTEST_SEEDED",
            "EXAM",
            exam.getId().toString(),
            "Seeded loadtest exam '" + title + "' (" + candidateCount + " candidates, " + proctorCount + " proctors)");

        return new LoadTestSeedResponse(exam.getId(), CANDIDATE_PREFIX, LOAD_TEST_PASSWORD, proctorUsernames);
    }

    @Override
    @Transactional
    public void cleanupLoadTest(UUID examId) {
        Exam exam = examRepository.findById(examId)
            .orElseThrow(() -> new NotFoundException("Exam not found: " + examId));

        List<ExamSession> sessions = sessionRepository.findByExamId(examId);
        if (!sessions.isEmpty()) {
            List<UUID> sessionIds = sessions.stream().map(ExamSession::getId).toList();
            signalRepository.deleteBySessionIdIn(sessionIds);
        }

        List<Flag> flags = flagRepository.findByExamId(examId);
        if (!flags.isEmpty()) {
            List<UUID> flagIds = flags.stream().map(Flag::getId).toList();
            reviewRepository.deleteByFlagIdIn(flagIds);
            flagRepository.deleteByExamId(examId);
        }

        sessionRepository.deleteByExamId(examId);

        List<ExamAssignment> assignments = assignmentRepository.findByExamId(examId);
        List<UUID> assignedUserIds = assignments.stream().map(ExamAssignment::getUserId).distinct().toList();
        assignmentRepository.deleteByExamId(examId);

        examRepository.delete(exam);

        if (!assignedUserIds.isEmpty()) {
            List<AppUser> candidatesForDeletion = userRepository.findAllByIdIn(assignedUserIds).stream()
                .filter(u -> u.getUsername().startsWith(CANDIDATE_PREFIX)
                    || u.getUsername().startsWith(PROCTOR_PREFIX))
                .filter(u -> assignmentRepository.findByUserId(u.getId()).isEmpty())
                .toList();
            if (!candidatesForDeletion.isEmpty()) {
                userRepository.deleteAllInBatch(candidatesForDeletion);
            }
        }

        auditService.record(
            "LOADTEST_CLEANED_UP",
            "EXAM",
            examId.toString(),
            "Cleaned up loadtest exam '" + exam.getTitle() + "'");
    }

    @Override
    public List<Map<String, Object>> listResults() {
        throw ApiException.notImplemented("GET /api/admin/loadtest/results");
    }

    @Override
    public Map<String, Object> getResult(String id) {
        throw ApiException.notImplemented("GET /api/admin/loadtest/results/" + id);
    }
}
