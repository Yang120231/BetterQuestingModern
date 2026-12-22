package dev.bqm.edit;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class Graph {

    private Graph() {}

    /** Kahn's algorithm avoids recursion on long dependency chains. */
    public static void validate(Map<UUID, ? extends Collection<UUID>> prerequisites) {
        Map<UUID, Integer> degree = new HashMap<>();
        Map<UUID, List<UUID>> children = new HashMap<>();
        ArrayDeque<UUID> roots = new ArrayDeque<>();
        prerequisites.forEach((id, parents) -> {
            degree.put(id, parents.size());
            if (parents.isEmpty()) {
                roots.add(id);
            }
            for (UUID parent : parents) {
                require(prerequisites.containsKey(parent), "reference");
                children.computeIfAbsent(parent, ignored -> new ArrayList<>())
                    .add(id);
            }
        });

        int visited = 0;
        while (!roots.isEmpty()) {
            UUID id = roots.remove();
            visited++;
            if (children.containsKey(id)) {
                for (UUID child : children.get(id)) {
                    if (degree.merge(child, -1, Integer::sum) == 0) {
                        roots.add(child);
                    }
                }
            }
        }
        require(visited == prerequisites.size(), "cycle");
    }

    public static void require(boolean value, String reason) {
        if (!value) {
            throw new IllegalArgumentException(reason);
        }
    }
}
