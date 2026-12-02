package cz.softiq.service.automation.watchdogSearch.service;

import static org.mockito.Mockito.*;

import cz.softiq.core.clients.CoreClientRepository;
import cz.softiq.service.watchdog.component.WatchDogManagementComponent;
import cz.softiq.service.watchdog.entity.WatchDogEntity;
import cz.softiq.service.watchdog.repository.WatchDogEstatesRepository;
import cz.softiq.service.watchdog.repository.WatchDogMembershipRepository;
import cz.softiq.service.watchdog.repository.WatchDogRepository;
import java.util.List;
import org.testng.annotations.Test;

public class WatchDogAccountMaintenanceComponentTest {
  @Test
  public void cleansOffersForMainAndChildWatchdogsWithoutDeletingWatchdogs() {
    var management = mock(WatchDogManagementComponent.class);
    var repository = mock(WatchDogRepository.class);
    var parent = new WatchDogEntity();
    parent.setId(1);
    var child = new WatchDogEntity();
    child.setId(2);
    child.setParentWatchDogId(1);
    when(repository.findAll()).thenReturn(List.of(parent, child));
    var component =
        new WatchDogAccountMaintenanceComponent(
            management,
            repository,
            mock(WatchDogEstatesRepository.class),
            mock(WatchDogMembershipRepository.class),
            mock(CoreClientRepository.class));
    component.deleteOldChildWatchDogResults();
    verify(repository).findAll();
    verify(management).deleteOldResults(parent);
    verify(management).deleteOldResults(child);
    verifyNoMoreInteractions(repository, management);
  }
}
