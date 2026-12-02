package cz.softiq.service.softiq.service.reporting;

import static org.mockito.Mockito.*;
import static org.testng.Assert.*;

import cz.softiq.core.email.CoreLogEntity;
import cz.softiq.core.email.CoreLogRepository;
import cz.softiq.core.email.CoreReportingEntity;
import cz.softiq.core.email.CoreReportingRepository;
import cz.softiq.service.softiq.model.enums.ReportType;
import cz.softiq.service.softiq.repository.TestReportRepository;
import cz.softiq.service.watchdog.repository.ReportingRepository;
import org.hibernate.cfg.Configuration;
import org.testng.annotations.DataProvider;
import org.testng.annotations.Test;

public class ReportingBulkDeletionTest {
  @DataProvider
  public Object[][] reportTypes() {
    return new Object[][] {{ReportType.ALL}, {ReportType.SCRAPER}, {ReportType.INFO}};
  }

  @Test(dataProvider = "reportTypes")
  public void deletesReportsInOneStatementWithoutLoadingBodiesAndPreservesFilters(ReportType type) {
    try (var factory =
            new Configuration()
                .addAnnotatedClass(CoreLogEntity.class)
                .addAnnotatedClass(CoreReportingEntity.class)
                .setProperty("hibernate.connection.url", "jdbc:h2:mem:bulkReports")
                .setProperty("hibernate.hbm2ddl.auto", "create-drop")
                .setProperty("hibernate.generate_statistics", "true")
                .buildSessionFactory();
        var session = factory.openSession()) {
      var transaction = session.beginTransaction();
      String body = "Large email body ".repeat(4096);
      for (int i = 0; i < 80; i++) {
        var report = new CoreReportingEntity();
        report.setEmailTo(i % 2 == 0 ? "info@softiq.cz" : "client@example.com");
        report.setSubject(i % 4 < 2 ? "Hlídací pes na nemovitosti" : "Other email");
        report.setBody(body);
        session.persist(report);
      }
      var log = new CoreLogEntity();
      log.setBody("Keep this log when deleting reports");
      session.persist(log);
      session.flush();
      session.clear();
      var stats = factory.getStatistics();
      stats.clear();
      var writes = mock(CoreReportingRepository.class);
      var reads = mock(ReportingRepository.class);
      var logs = mock(CoreLogRepository.class);
      var component =
          new ReportingPersistenceComponent(
              writes, reads, mock(TestReportRepository.class), logs, session);
      component.deleteAllReports(type);
      assertEquals(stats.getEntityLoadCount(), 0L, "Bulk deletion must never load email bodies");
      assertEquals(stats.getPrepareStatementCount(), 1L, "Deletion must use one SQL statement");
      verifyNoInteractions(writes, reads, logs);
      var remaining =
          session
              .createQuery("from CoreReportingEntity", CoreReportingEntity.class)
              .getResultList();
      assertEquals(remaining.size(), type == ReportType.ALL ? 0 : 40);
      for (var report : remaining) {
        if (type == ReportType.INFO) assertEquals(report.getEmailTo(), "client@example.com");
        if (type == ReportType.SCRAPER) assertEquals(report.getSubject(), "Other email");
      }
      assertEquals(
          session.createQuery("select count(l) from CoreLogEntity l", Long.class).getSingleResult(),
          1L);
      transaction.rollback();
    }
  }

  @Test
  public void deletesLogsInOneStatementWithoutLoadingBodiesAndPreservesReports() {
    try (var factory =
            new Configuration()
                .addAnnotatedClass(CoreLogEntity.class)
                .addAnnotatedClass(CoreReportingEntity.class)
                .setProperty("hibernate.connection.url", "jdbc:h2:mem:bulkLogs")
                .setProperty("hibernate.hbm2ddl.auto", "create-drop")
                .setProperty("hibernate.generate_statistics", "true")
                .buildSessionFactory();
        var session = factory.openSession()) {
      var transaction = session.beginTransaction();
      String body = "Large log body ".repeat(4096);
      for (int i = 0; i < 80; i++) {
        var log = new CoreLogEntity();
        log.setBody(body);
        session.persist(log);
      }
      var report = new CoreReportingEntity();
      report.setBody("Keep this report when deleting logs");
      session.persist(report);
      session.flush();
      session.clear();
      var stats = factory.getStatistics();
      stats.clear();
      var writes = mock(CoreReportingRepository.class);
      var reads = mock(ReportingRepository.class);
      var logs = mock(CoreLogRepository.class);
      var component =
          new ReportingPersistenceComponent(
              writes, reads, mock(TestReportRepository.class), logs, session);
      component.deleteAllLogs();
      assertEquals(stats.getEntityLoadCount(), 0L);
      assertEquals(stats.getPrepareStatementCount(), 1L);
      verifyNoInteractions(writes, reads, logs);
      assertEquals(
          session.createQuery("select count(l) from CoreLogEntity l", Long.class).getSingleResult(),
          0L);
      assertEquals(
          session
              .createQuery("select count(r) from CoreReportingEntity r", Long.class)
              .getSingleResult(),
          1L);
      transaction.rollback();
    }
  }
}
