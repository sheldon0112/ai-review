package io.sheldon.ai.review.service;

import io.sheldon.ai.review.entity.MrReviewLog;
import io.sheldon.ai.review.entity.PushReviewLog;

import java.util.List;

/**
 * @author Sheldon
 * @version 1.0.0
 * @description ReviewService
 */
public interface ReviewService {

    void insertMrReviewLog(MrReviewLog entity);

    void insertPushReviewLog(PushReviewLog entity);

    List<MrReviewLog> getMrReviewLogs(List<String> authors, List<String> projectNames,
                                      Long updatedAtGte, Long updatedAtLte);

    List<PushReviewLog> getPushReviewLogs(List<String> authors, List<String> projectNames,
                                          Long updatedAtGte, Long updatedAtLte);

    List<String> getMrDistinctAuthors();

    List<String> getMrDistinctProjectNames();

    List<String> getPushDistinctAuthors();

    List<String> getPushDistinctProjectNames();

    boolean hasMrReviewForCommit(String projectName, String commitSha);

    boolean hasPushReviewForCommit(String projectName, String commitSha);
}
