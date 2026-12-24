package dev.bqm.client;

import static org.junit.Assert.*;

import java.util.Random;
import java.util.UUID;

import org.junit.Test;

import dev.bqm.client.QuestModel.Chapter;
import dev.bqm.client.QuestModel.Node;

public class MapIndexTest {

    @Test
    public void indexedPickingMatchesPainterOrderAcrossShapesAndNegativeCoordinates() {
        Chapter chapter = new Chapter();
        Random random = new Random(2212);
        Shape[] shapes = Shape.values();
        for (int i = 0; i < 300; i++) {
            Node node = add(chapter, random.nextInt(400) - 200, random.nextInt(400) - 200);
            node.shape = shapes[1 + i % (shapes.length - 1)];
            node.w = 10 + random.nextInt(60);
        }
        MapIndex index = chapter.index();
        for (int x = -230; x <= 230; x += 7) {
            for (int y = -230; y <= 230; y += 9) {
                Node expected = null;
                for (Node node : chapter.nodes.values()) {
                    if (node.contains(x, y)) {
                        expected = node;
                    }
                }
                assertSame(expected, index.hit(x, y));
            }
        }
    }

    @Test
    public void crossingEdgesAndDraggedNodesSurviveCullingAndCameraChanges() {
        Chapter chapter = new Chapter();
        Node left = add(chapter, -300, 0);
        Node right = add(chapter, 300, 0);
        chapter.edges.add(new Wire(left, right, Theme.Path.STRAIGHT));
        MapIndex index = chapter.index();
        Camera camera = new Camera(.1, 4);
        camera.resize(10, 10, 100, 100);
        index.view(camera);
        assertTrue(index.visible.isEmpty());
        assertTrue(index.lines.get(0));
        assertTrue(
            index.candidates(300, 0)
                .get(0));
        assertTrue(index.visible.isEmpty());
        camera.x = 300;
        index.view(camera);
        assertTrue(index.visible.get(1));
        assertFalse(index.visible.get(0));
        camera.zoom = .1;
        camera.resize(10, 10, 200, 100);
        index.view(camera);
        assertEquals(2, index.visible.cardinality());
        camera.y = 900;
        index.view(camera);
        assertTrue(index.lines.isEmpty());
    }

    @Test
    public void repeatedQuestUpdatesBothChaptersWithoutDoubleCountingOrReplacingIndexedNodes() {
        QuestModel book = new QuestModel();
        Chapter first = new Chapter();
        Chapter other = new Chapter();
        first.id = new UUID(1, 1);
        other.id = new UUID(1, 2);
        Node canonical = add(first, 0, 0);
        Node duplicate = add(other, 80, 80);
        canonical.state = duplicate.state = QuestModel.State.ACTIVE;
        book.nodes.put(canonical.id, canonical);
        MapIndex index = other.index();
        QuestModel next = new QuestModel(book);
        next.chapters.put(first.id, first);
        next.chapters.put(other.id, other);
        Node update = new Node();
        update.id = canonical.id;
        update.state = QuestModel.State.PENDING;
        update.search = "finished";
        update.chapter = other.id;
        next.applyProgress(update);
        update.chapter = first.id;
        next.applyProgress(update);
        assertEquals(1, next.done);
        assertEquals(1, next.pending);
        assertEquals(1, other.pending);
        assertEquals(1, first.pending);
        assertSame(duplicate, index.hit(80, 80));
        assertEquals(
            2,
            next.search("finished")
                .size());
        update.state = QuestModel.State.CLAIMED;
        next.applyProgress(update);
        assertEquals(1, next.done);
        assertEquals(0, next.pending);
    }

    private static Node add(Chapter chapter, int x, int y) {
        Node node = new Node();
        node.x = x;
        node.y = y;
        node.w = node.h = 32;
        node.id = new UUID(0, chapter.nodes.size());
        chapter.nodes.put(node.id, node);
        return node;
    }
}
