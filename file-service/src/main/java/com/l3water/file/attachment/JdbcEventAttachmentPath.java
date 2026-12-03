package com.l3water.file.attachment;

import java.util.List;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Conditional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import com.l3water.file.config.FileDbUrlPresentCondition;

@Component
@Conditional(FileDbUrlPresentCondition.class)
public class JdbcEventAttachmentPath implements EventAttachmentPathPort {

    private static final String EXISTS_SQL = """
            select 1 from attachment
            where concat(
              case
                when Path is null or Path = '' then '/fileUpload/'
                when Path like '/fileUpload/%' then
                  concat(Path, case when right(Path, 1) = '/' then '' else '/' end)
                else concat('/fileUpload/', Path, case when right(Path, 1) = '/' then '' else '/' end)
              end,
              File_Name
            ) = ?
            limit 1
            """;

    private final JdbcTemplate jdbc;

    public JdbcEventAttachmentPath(@Qualifier("fileJdbcTemplate") JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean existsByFullPath(String fullPath) {
        List<Integer> rows = jdbc.queryForList(EXISTS_SQL, Integer.class, fullPath);
        return !rows.isEmpty();
    }
}
