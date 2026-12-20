package ru.campus.portal.repository;

import java.util.*;
import java.time.*;
import java.math.*;
import ru.campus.portal.service.GpaService.Attempt;

public interface GpaRepository {
    List<Attempt> attempts(long student);
}
