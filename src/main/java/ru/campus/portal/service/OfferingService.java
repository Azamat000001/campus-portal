package ru.campus.portal.service;

import ru.campus.portal.exception.ConflictException;
import ru.campus.portal.exception.ResourceNotFoundException;
import ru.campus.portal.exception.ValidationException;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import ru.campus.portal.repository.OfferingRepository;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.PortalUserDetails;
import ru.campus.portal.model.OfferingRoster;
import java.util.stream.Collectors;

@Service
public class OfferingService {
    private final OfferingRepository repository;
    private final AuditService audit;

    public OfferingService(OfferingRepository repository, AuditService audit) {
        this.repository = repository;
        this.audit = audit;
    }

    public record Input(@Positive long courseId, @Positive long semesterId, @Positive long teacherId,
                        @Positive long groupId, @Positive int sectionNumber, @Positive int credits,
                        @Positive int capacity) {}
    public record Enrollment(@Positive long studentId) {}
    public record Mark(@Positive long enrollmentId, @NotBlank @Size(max=120) String assessment,
                       @NotNull @DecimalMin("0") @Digits(integer=5,fraction=2) BigDecimal score,
                       @Positive @Digits(integer=5,fraction=2) BigDecimal maxScore,
                       @Pattern(regexp="ASSIGNMENT|MIDTERM|EXAM|FINAL") String category,
                       @Positive @Digits(integer=5,fraction=2) BigDecimal weight) {
        public Mark(long enrollmentId,String assessment,BigDecimal score) {
            this(enrollmentId,assessment,score,null,null,null);
        }
        public Mark {
            if (maxScore==null) maxScore=BigDecimal.valueOf(100);
            if (category==null) category="ASSIGNMENT";
            if (weight==null) weight=BigDecimal.ONE;
        }
        @AssertTrue(message="Проверьте баллы и название работы")
        public boolean isValidMark() {
            return score!=null && score.compareTo(maxScore)<=0 && assessment!=null &&
                   !assessment.strip().startsWith("Задание #");
        }
    }
    public record Offering(long id,String course,String semester,String teacher,String groupName,
                           int capacity,int credits,long enrolled) {}
    public record Grade(String assessment,BigDecimal score) {}
    public record StudentRow(long enrollmentId,long studentId,String fullName,List<Grade> grades) {
        public StudentRow { grades = List.copyOf(grades); }
    }

    private static ResponseStatusException forbidden() {
        return new ResponseStatusException(HttpStatus.FORBIDDEN, "Нет доступа к проведению курса");
    }

    public List<Offering> list(PortalUserDetails user) {
        if (user == null) throw forbidden();
        return repository.list(user.role(), user.personId());
    }

    @Transactional
    public long create(Input input, PortalUserDetails user) {
        if (user == null || !"ADMIN".equals(user.role())) throw forbidden();
        var ids = repository.create(input.semesterId(), input.teacherId(), input.sectionNumber(), input.credits(), input.capacity(), input.courseId(), input.groupId());
        if (ids.isEmpty()) throw new ValidationException("Выберите активный курс и группу");
        audit.record(user,"OFFERING_CREATED","COURSE_OFFERING",ids.get(0),null,input);
        return ids.get(0);
    }

    @Transactional
    public long enroll(long id, Enrollment input, PortalUserDetails user) {
        if (user == null || !"ADMIN".equals(user.role())) throw forbidden();
        // Separate count statement after the lock sees the previous transaction's committed insert.
        var capacities = repository.lockCapacity(id);
        if (capacities.isEmpty()) throw new ResourceNotFoundException("Проведение курса не найдено");
        long count = repository.enrollmentCount(id);
        if (count >= capacities.get(0)) throw new ConflictException("Свободных мест нет");
        var ids = repository.enroll(id, input.studentId());
        if (ids.isEmpty()) throw new ValidationException("Студент не входит в группу");
        audit.record(user,"OFFERING_ENROLLED","OFFERING_ENROLLMENT",ids.get(0),null,
                Map.of("studentId",input.studentId(),"offeringId",id));
        return ids.get(0);
    }

    @Transactional(readOnly=true)
    public List<StudentRow> roster(long id, PortalUserDetails user) {
        if (user == null) throw forbidden();
        var rows = repository.roster(id,user.role(),user.personId());
        if (rows.isEmpty()) throw forbidden();
        var grouped = rows.stream().filter(row -> row.enrollmentId()!=null)
                .collect(Collectors.groupingBy(row -> row.enrollmentId(), LinkedHashMap::new, Collectors.toList()));
        var offering = new OfferingRoster.OfferingRef(id);
        var roster = new OfferingRoster(offering, grouped.entrySet().stream().map(entry -> {
            var first = entry.getValue().get(0);
            var assessments = entry.getValue().stream().filter(row -> row.assessment()!=null)
                    .map(row -> new OfferingRoster.Assessment(row.assessment(),row.score())).toList();
            return new OfferingRoster.Enrollment(entry.getKey(), offering,
                    new OfferingRoster.StudentRef(first.studentId(),first.fullName()), assessments);
        }).toList());
        return roster.enrollments().stream().map(enrollment -> new StudentRow(enrollment.id(),
                enrollment.student().id(), enrollment.student().fullName(), enrollment.assessments().stream()
                .map(assessment -> new Grade(assessment.name(),assessment.score())).toList())).toList();
    }

    @Transactional
    public long grade(long id, Mark input, PortalUserDetails user) {
        if (user == null || !"TEACHER".equals(user.role())) throw forbidden();
        if (!input.isValidMark()) throw new ValidationException();
        boolean defaults = input.maxScore().compareTo(BigDecimal.valueOf(100))==0 &&
                input.weight().compareTo(BigDecimal.ONE)==0 && input.category().equals("ASSIGNMENT");
        var ids = repository.saveGrade(id,user.personId(),input.enrollmentId(),input.assessment().strip(),
                input.score(),input.maxScore(),input.category(),input.weight(),defaults);
        if (ids.isEmpty()) {
            var unchanged = repository.unchangedGrade(id, user.personId(), input.enrollmentId(), input.assessment().strip(), input.score(), input.maxScore(), input.category(), input.weight());
            if (unchanged.isEmpty()) throw forbidden();
            return unchanged.get(0);
        }
        repository.notifyGrade(user.id(), ids.get(0));
        audit.record(user,"OFFERING_GRADED","OFFERING_GRADE",ids.get(0),null,input);
        return ids.get(0);
    }

    @Transactional(readOnly=true)
    public List<Map<String,Object>> history(long id, PortalUserDetails user) {
        roster(id,user);
        return repository.history(id, user.role(), user.personId());
    }
}
