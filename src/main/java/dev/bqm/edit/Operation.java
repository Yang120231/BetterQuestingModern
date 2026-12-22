package dev.bqm.edit;

import java.util.Collection;
import java.util.UUID;

import net.minecraft.nbt.NBTTagCompound;

import betterquesting.api.utils.NBTConverter.UuidValueType;

public enum Operation {

    HELLO,
    BACKUP,
    RESTORE,
    UNDO,
    REDO,
    NEW_CHAPTER,
    RENAME,
    EARLIER,
    LATER,
    DELETE_CHAPTER,
    CREATE,
    COPY,
    DELETE,
    MOVE,
    RESIZE,
    ALIGN_X,
    ALIGN_Y,
    SPACE_X,
    SPACE_Y,
    LINK,
    UNLINK,
    RELATION,
    STYLE,
    PROPERTIES,
    DECORATE,
    REMOVE_DECORATION;

    public NBTTagCompound request(UUID chapter, Collection<UUID> selection) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString("op", name());
        if (chapter != null) {
            tag.setString("chapter", chapter.toString());
        }
        tag.setTag("selection", UuidValueType.QUEST.writeIds(selection));
        return tag;
    }
}
