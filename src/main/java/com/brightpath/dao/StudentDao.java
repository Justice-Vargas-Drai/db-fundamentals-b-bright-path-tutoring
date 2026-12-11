package com.brightpath.dao;

import com.brightpath.db.Database;
import com.brightpath.model.Student;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Create, read, update and delete for students. Every statement is parameterised. */
public final class StudentDao {

    private static final String INSERT =
            "INSERT INTO student (guardian_id, full_name) VALUES (?, ?) RETURNING student_id";
    private static final String SELECT_BY_ID =
            "SELECT student_id, guardian_id, full_name FROM student WHERE student_id = ?";
    private static final String SELECT_ALL =
            "SELECT student_id, guardian_id, full_name FROM student ORDER BY full_name";
    private static final String UPDATE =
            "UPDATE student SET guardian_id = ?, full_name = ? WHERE student_id = ?";
    private static final String DELETE =
            "DELETE FROM student WHERE student_id = ?";

    /** Saves a new student and returns it with its generated id. */
    public Student create(Student student) {
        try (Connection connection = Database.open();
             PreparedStatement statement = connection.prepareStatement(INSERT)) {
            statement.setLong(1, student.guardianId());
            statement.setString(2, student.fullName());
            try (ResultSet row = statement.executeQuery()) {
                if (!row.next()) {
                    throw new DataAccessException("Could not create student: the database returned no id");
                }
                return new Student(row.getLong(1), student.guardianId(), student.fullName());
            }
        } catch (SQLException e) {
            throw SqlErrors.translate("create student", e);
        }
    }

    public Optional<Student> findById(long studentId) {
        try (Connection connection = Database.open();
             PreparedStatement statement = connection.prepareStatement(SELECT_BY_ID)) {
            statement.setLong(1, studentId);
            try (ResultSet row = statement.executeQuery()) {
                return row.next() ? Optional.of(map(row)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw SqlErrors.translate("read student " + studentId, e);
        }
    }

    public List<Student> findAll() {
        try (Connection connection = Database.open();
             PreparedStatement statement = connection.prepareStatement(SELECT_ALL);
             ResultSet rows = statement.executeQuery()) {
            List<Student> students = new ArrayList<>();
            while (rows.next()) {
                students.add(map(rows));
            }
            return students;
        } catch (SQLException e) {
            throw SqlErrors.translate("list students", e);
        }
    }

    /** @return true if a student was changed, false if no student has that id */
    public boolean update(Student student) {
        long id = Objects.requireNonNull(student.studentId(), "A student must have an id to be updated");
        try (Connection connection = Database.open();
             PreparedStatement statement = connection.prepareStatement(UPDATE)) {
            statement.setLong(1, student.guardianId());
            statement.setString(2, student.fullName());
            statement.setLong(3, id);
            return statement.executeUpdate() == 1;
        } catch (SQLException e) {
            throw SqlErrors.translate("update student " + id, e);
        }
    }

    /** @return true if a student was deleted, false if no student has that id */
    public boolean delete(long studentId) {
        try (Connection connection = Database.open();
             PreparedStatement statement = connection.prepareStatement(DELETE)) {
            statement.setLong(1, studentId);
            return statement.executeUpdate() == 1;
        } catch (SQLException e) {
            throw SqlErrors.translate("delete student " + studentId, e);
        }
    }

    private static Student map(ResultSet row) throws SQLException {
        return new Student(row.getLong("student_id"), row.getLong("guardian_id"), row.getString("full_name"));
    }
}
