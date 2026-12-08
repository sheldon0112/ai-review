package io.sheldon.ai.review.service.impl;

import io.sheldon.ai.review.entity.MrReviewLog;
import io.sheldon.ai.review.entity.PushReviewLog;
import io.sheldon.ai.review.repository.MrReviewLogRepository;
import io.sheldon.ai.review.repository.PushReviewLogRepository;
import io.sheldon.ai.review.service.ReviewService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * @author Sheldon
 * @version 1.0.0
 * @description ReviewServiceImpl
 */
@Slf4j
@Service
public class ReviewServiceImpl implements ReviewService {

    @Autowired
    private MrReviewLogRepository mrReviewLogRepository;

    @Autowired
    private PushReviewLogRepository pushReviewLogRepository;

    @Override
    public void insertMrReviewLog(MrReviewLog entity) {
        try {
            mrReviewLogRepository.save(entity);
            log.info("MR review log saved: {} by {}", entity.getProjectName(), entity.getAuthor());
        } catch (Exception e) {
            log.error("Error saving MR review log: {}", e.getMessage(), e);
        }
    }

    @Override
    public void insertPushReviewLog(PushReviewLog entity) {
        try {
            pushReviewLogRepository.save(entity);
            log.info("Push review log saved: {} by {}", entity.getProjectName(), entity.getAuthor());
        } catch (Exception e) {
            log.error("Error saving push review log: {}", e.getMessage(), e);
        }
    }

    @Override
    public List<MrReviewLog> getMrReviewLogs(List<String> authors, List<String> projectNames,
                                             Long updatedAtGte, Long updatedAtLte) {
        return mrReviewLogRepository.findByFilters(
                authors != null && authors.isEmpty() ? null : authors,
                projectNames != null && projectNames.isEmpty() ? null : projectNames,
                updatedAtGte, updatedAtLte
        );
    }

    @Override
    public List<PushReviewLog> getPushReviewLogs(List<String> authors, List<String> projectNames,
                                                 Long updatedAtGte, Long updatedAtLte) {
        return pushReviewLogRepository.findByFilters(
                authors != null && authors.isEmpty() ? null : authors,
                projectNames != null && projectNames.isEmpty() ? null : projectNames,
                updatedAtGte, updatedAtLte
        );
    }

    @Override
    public List<String> getMrDistinctAuthors() {
        return mrReviewLogRepository.findDistinctAuthors();
    }

    @Override
    public List<String> getMrDistinctProjectNames() {
        return mrReviewLogRepository.findDistinctProjectNames();
    }

    @Override
    public List<String> getPushDistinctAuthors() {
        return pushReviewLogRepository.findDistinctAuthors();
    }

    @Override
    public List<String> getPushDistinctProjectNames() {
        return pushReviewLogRepository.findDistinctProjectNames();
    }

    @Override
    public boolean hasMrReviewForCommit(String projectName, String commitSha) {
        if (projectName == null || projectName.isBlank() || commitSha == null || commitSha.isBlank()) {
            return false;
        }
        return mrReviewLogRepository.existsByProjectNameAndCommitSha(projectName, commitSha);
    }

    @Override
    public boolean hasPushReviewForCommit(String projectName, String commitSha) {
        if (projectName == null || projectName.isBlank() || commitSha == null || commitSha.isBlank()) {
            return false;
        }
        return pushReviewLogRepository.existsByProjectNameAndCommitSha(projectName, commitSha);
    }
}
