package com.teamflow.document.api;

import com.teamflow.document.entity.DocumentEntity;
import com.teamflow.document.mapper.DocumentMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DocumentModuleApiImplTest {

    @Mock
    private DocumentMapper mapper;

    @Test
    void delegatesDocumentSearch() {
        DocumentModuleApi api = new DocumentModuleApiImpl(mapper);
        DocumentEntity document = new DocumentEntity();
        document.setId(10L);
        when(mapper.countSearch(1L, "%Release%")).thenReturn(1L);
        when(mapper.search(1L, "%Release%", "Release", 20, 0L)).thenReturn(List.of(document));

        assertEquals(1L, api.countSearch(1L, "%Release%"));
        assertEquals(List.of(document), api.search(1L, "%Release%", "Release", 20, 0L));

        verify(mapper).countSearch(1L, "%Release%");
        verify(mapper).search(1L, "%Release%", "Release", 20, 0L);
    }
}
