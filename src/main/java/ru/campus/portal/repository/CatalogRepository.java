package ru.campus.portal.repository;

import java.util.*;
import java.time.*;
import java.math.*;

public interface CatalogRepository {
    List<Map<String,Object>> courses();
    List<Map<String,Object>> lockCourse(long id);
    int setActive(boolean active, long id);
    int updateFaculty(String name, long id);
    int updateDepartment(String name, Long parent, long id);
    int updateProgram(String name, Long parent, long id);
    int updateGroupProgramName(String name, long id);
    List<Map<String,Object>> lockCatalogRow(String table, long id);
}
