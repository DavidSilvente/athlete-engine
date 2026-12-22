package com.athleteengine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The {@code decision} ("accept" or "reject") form of the Adjustment headed {@code lever} on an
 * occurrence page: where it posts and the hidden fields naming the Adjustment, CSRF token aside.
 *
 * @param params name and value pairs, in page order
 */
record DecisionForm(String action, List<String[]> params) {

  private static final Pattern HIDDEN =
      Pattern.compile("<input type=\"hidden\" name=\"([^\"]+)\" value=\"([^\"]*)\"");

  /** The form on {@code page}; fails if absent. */
  static DecisionForm on(String page, String lever, String decision) {
    Matcher form =
        Pattern.compile(
                "(?s)<h3>"
                    + Pattern.quote(lever)
                    + "</h3>.*?<form method=\"post\" action=\"([^\"]*/adjustments/"
                    + decision
                    + ")\">(.*?)</form>")
            .matcher(page);
    assertThat(form.find()).as("a %s form for %s", decision, lever).isTrue();
    List<String[]> params = new ArrayList<>();
    Matcher hidden = HIDDEN.matcher(form.group(2));
    while (hidden.find()) {
      if (!hidden.group(1).equals("_csrf")) {
        params.add(new String[] {hidden.group(1), hidden.group(2)});
      }
    }
    return new DecisionForm(form.group(1), params);
  }
}
