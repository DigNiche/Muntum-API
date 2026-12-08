
CREATE TABLE editor_picks (
                              id BINARY(16) NOT NULL,

                              title VARCHAR(100) NOT NULL,
                              description TEXT NOT NULL,
                              image_url VARCHAR(500) NOT NULL,

                              created_at DATETIME(6) NOT NULL,
                              created_by BINARY(16) NOT NULL,

                              updated_at DATETIME(6) NULL,
                              updated_by BINARY(16) NULL,

                              deleted_at DATETIME(6) NULL,
                              deleted_by BINARY(16) NULL,

                              PRIMARY KEY (id),

                              INDEX idx_editor_picks_deleted_created (
        deleted_at,
        created_at,
        id
    )
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4;


CREATE TABLE editor_pick_programs (
                                      id BINARY(16) NOT NULL,

                                      editor_pick_id BINARY(16) NOT NULL,
                                      program_id BINARY(16) NOT NULL,

                                      display_order INT NOT NULL,

                                      PRIMARY KEY (id),

                                      CONSTRAINT uk_editor_pick_programs_pick_program
                                          UNIQUE (editor_pick_id, program_id),

                                      CONSTRAINT uk_editor_pick_programs_pick_order
                                          UNIQUE (editor_pick_id, display_order),

                                      CONSTRAINT chk_editor_pick_programs_order
                                          CHECK (display_order BETWEEN 1 AND 5),

                                      INDEX idx_editor_pick_programs_program_id (
        program_id
    ),

                                      CONSTRAINT fk_editor_pick_programs_pick
                                          FOREIGN KEY (editor_pick_id)
                                              REFERENCES editor_picks (id)
                                              ON DELETE RESTRICT,

                                      CONSTRAINT fk_editor_pick_programs_program
                                          FOREIGN KEY (program_id)
                                              REFERENCES programs (id)
                                              ON DELETE RESTRICT

) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4;
