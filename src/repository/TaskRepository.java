package repository;

import model.Task;

import java.util.List;
import java.util.Optional;

/** Storage abstraction. The service depends on this interface, not on a concrete store. */
public interface TaskRepository {
    /** Saves the task. A task with id 0 gets a new id; the stored task is returned. */
    Task save(Task task);
    Optional<Task> findById(int id);
    List<Task> findAll();
    boolean delete(int id);
}
