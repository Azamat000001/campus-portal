package ru.campus.portal.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import ru.campus.portal.repository.GpaRepository;
import org.springframework.web.server.ResponseStatusException;
import ru.campus.portal.model.PortalUserDetails;

@Service
public class GpaService {
    private final GpaRepository repository;
    private final NavigableMap<BigDecimal,BigDecimal> scale = new TreeMap<>();

    public GpaService(GpaRepository repository, @Value("${campus.gpa.scale:0=0,60=1,70=2,80=3,90=4}") String config) {
        this.repository = repository;
        for (String entry : config.split(",", -1)) {
            String[] pair = entry.split("=", -1);
            if (pair.length != 2) throw new IllegalArgumentException("Invalid GPA scale");
            var min = new BigDecimal(pair[0].trim());
            var points = new BigDecimal(pair[1].trim());
            if (min.signum()<0 || min.compareTo(BigDecimal.valueOf(100))>0 ||
                    points.signum()<0 || points.compareTo(BigDecimal.valueOf(4))>0 ||
                    scale.put(min,points)!=null) throw new IllegalArgumentException("Invalid GPA range");
        }
        if (!scale.containsKey(BigDecimal.ZERO) || scale.get(BigDecimal.ZERO).signum()!=0)
            throw new IllegalArgumentException("GPA scale must start at zero");
        BigDecimal previous = BigDecimal.ZERO;
        for (var point : scale.values()) {
            if (point.compareTo(previous)<0) throw new IllegalArgumentException("GPA scale must increase");
            previous = point;
        }
    }

    public record Attempt(long semesterId,String semester,long courseId,int credits,BigDecimal percent) {}
    public record Term(long semesterId,String semester,BigDecimal gpa,long credits) {}
    public record Result(BigDecimal cumulativeGpa,long credits,List<Term> semesters) {}

    public Result mine(PortalUserDetails user) {
        if (user == null || !"STUDENT".equals(user.role())) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        return calculate(repository.attempts(user.personId()));
    }

    Result calculate(List<Attempt> newestFirst) {
        var latest = new LinkedHashMap<Long,Attempt>();
        var terms = new LinkedHashMap<Long,Map<Long,Attempt>>();
        for (var row : newestFirst) {
            latest.putIfAbsent(row.courseId,row);
            terms.computeIfAbsent(row.semesterId,k->new LinkedHashMap<>()).putIfAbsent(row.courseId,row);
        }
        var total = summarize(latest.values());
        return new Result(total.gpa,total.credits,terms.values().stream().map(m->summarize(m.values())).toList());
    }

    private Term summarize(Collection<Attempt> rows) {
        if (rows.isEmpty()) return new Term(0,"",null,0);
        var first = rows.iterator().next();
        long earned = 0, attempted = 0;
        BigDecimal sum = BigDecimal.ZERO;
        for (var row : rows) {
            var points = scale.floorEntry(row.percent).getValue();
            attempted += row.credits;
            if (points.signum()>0) earned += row.credits;
            sum = sum.add(points.multiply(BigDecimal.valueOf(row.credits)));
        }
        return new Term(first.semesterId,first.semester,sum.divide(BigDecimal.valueOf(attempted),2,RoundingMode.HALF_UP),earned);
    }
}
