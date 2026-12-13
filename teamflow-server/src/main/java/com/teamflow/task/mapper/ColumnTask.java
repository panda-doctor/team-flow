package com.teamflow.task.mapper;

/** 看板列内的轻量行：只包含排序需要的 id 与 position。 */
public class ColumnTask {

    private Long id;
    private Long position;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getPosition() {
        return position;
    }

    public void setPosition(Long position) {
        this.position = position;
    }
}
