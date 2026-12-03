package org.alfresco.share;

import lombok.extern.slf4j.Slf4j;
import org.testng.IRetryAnalyzer;
import org.testng.ITestResult;

@Slf4j
public class RetryAnalyzer implements IRetryAnalyzer
{
    private int retryCount = 0;
    private final int MAX_RETRIES = 2;

    @Override
    public boolean retry(ITestResult result)
    {
      String methodName = result.getMethod().getMethodName();
      if (result.getStatus() != ITestResult.FAILURE)
      {
        return false;
      }
      if (isEnvironmentUnavailable(result.getThrowable()))
      {
        log.error("NOT RERUNNING FAILED TEST {}: environment is unavailable", methodName);
        return false;
      }
      if (retryCount < MAX_RETRIES)
      {
        log.warn("RERUNNING FAILED TEST {}, {}", methodName, retryCount);
        retryCount++;
        return true;
      }
      return false;
    }

    private static boolean isEnvironmentUnavailable(Throwable throwable)
    {
      for (Throwable t = throwable; t != null; t = t.getCause())
      {
        if (t instanceof EnvironmentUnavailableException)
        {
          return true;
        }
      }
      return false;
    }
}