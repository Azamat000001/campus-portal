package ru.campus.portal.repository;

import java.util.*;
import java.time.*;
import java.math.*;

public interface StructureRepository {
    List<Map<String,Object>> faculties();
    List<Map<String,Object>> departments();
    List<Map<String,Object>> programs();
    List<Map<String,Object>> groups();
    List<Long> createFaculty(String name);
    List<Long> createDepartment(String name, Long parent);
    List<Long> createProgram(String name, Long parent);
    List<Map<String,Object>> lockGroup(long group);
    int linkGroup(long program, long group);
}
