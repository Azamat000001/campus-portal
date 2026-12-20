package ru.campus.portal.repository;

import java.util.*;
import java.time.*;
import java.math.*;

public interface RecoveryRepository {
    int issue(String digest, long student);
    List<Long> lockToken(String digest);
    int consume(String hash, String digest);
}
