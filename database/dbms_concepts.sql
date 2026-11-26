
USE repolens;

-- =========================================
-- 1. STORED PROCEDURE
-- Get statistics for a repository
-- =========================================

DROP PROCEDURE IF EXISTS GetRepositoryStatistics;

DELIMITER //

CREATE PROCEDURE GetRepositoryStatistics(IN repoId BIGINT)
BEGIN
    SELECT
        r.name AS repository_name,
        (SELECT COUNT(*) FROM commits c
         WHERE c.repository_id = r.id) AS total_commits,

        (SELECT COUNT(*) FROM repository_contributors rc
         WHERE rc.repository_id = r.id) AS total_contributors,

        (SELECT COUNT(*) FROM issues i
         WHERE i.repository_id = r.id
         AND LOWER(i.state) = 'open') AS open_issues,

        (SELECT COUNT(*) FROM pull_requests p
         WHERE p.repository_id = r.id) AS total_pull_requests,

        (SELECT COUNT(*) FROM releases rel
         WHERE rel.repository_id = r.id) AS total_releases

    FROM repositories r
    WHERE r.id = repoId;
END //

DELIMITER ;


-- =========================================
-- 2. FUNCTION
-- Calculate total commits in a repository
-- =========================================

DROP FUNCTION IF EXISTS GetTotalCommits;

DELIMITER //

CREATE FUNCTION GetTotalCommits(repoId BIGINT)
RETURNS INT
READS SQL DATA
BEGIN
    DECLARE total INT DEFAULT 0;

    SELECT COUNT(*) INTO total
    FROM commits
    WHERE repository_id = repoId;

    RETURN total;
END //

DELIMITER ;


-- =========================================
-- 3. TRIGGER
-- Automatically update repository timestamp
-- =========================================

DROP TRIGGER IF EXISTS before_repository_update;

DELIMITER //

CREATE TRIGGER before_repository_update
BEFORE UPDATE ON repositories
FOR EACH ROW
BEGIN
    SET NEW.updated_at = CURRENT_TIMESTAMP(6);
END //

DELIMITER ;


-- =========================================
-- 4. CURSOR
-- Process repositories one by one
-- =========================================

DROP PROCEDURE IF EXISTS ProcessRepositories;

DELIMITER //

CREATE PROCEDURE ProcessRepositories()
BEGIN
    DECLARE finished INT DEFAULT 0;
    DECLARE repoId BIGINT;

    DECLARE repo_cursor CURSOR FOR
        SELECT id FROM repositories;

    DECLARE CONTINUE HANDLER FOR NOT FOUND
        SET finished = 1;

    OPEN repo_cursor;

    read_loop: LOOP

        FETCH repo_cursor INTO repoId;

        IF finished = 1 THEN
            LEAVE read_loop;
        END IF;

        SELECT
            repoId AS processed_repository_id,
            GetTotalCommits(repoId) AS total_commits;

    END LOOP;

    CLOSE repo_cursor;
END //

DELIMITER ;


-- =========================================
-- 5. TEST ALL FOUR CONCEPTS
-- =========================================

-- Test Stored Procedure
CALL GetRepositoryStatistics(1);

-- Test Function
SELECT GetTotalCommits(1) AS total_commits;

-- Test Trigger
-- Updates timestamp when a repository is updated
UPDATE repositories
SET name = name
WHERE id = 1;

-- Test Cursor
CALL ProcessRepositories();

