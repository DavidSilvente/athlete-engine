# Training load and fatigue across disciplines

*Research note for product discovery. Compiled 2026-12-08. Status: input to the discovery interview. It describes evidence and does not make product decisions.*

> **Scope.** Athlete Engine targets **any athlete who combines several disciplines**, for example strength + running, cycling + swimming, or a team sport + gym. Most of the evidence below applies to any combination: sRPE, Banister/ATL-CTL-TSB, ACWR, concurrent-training interference and the product landscape.
>
> **Strength + boxing** is the founder's own case, so this note uses it as the **worked example**. Boxing-specific sections, such as "Relevance to boxing", show how to check the general evidence against one particular discipline. Repeat that check for any other discipline the product supports.

## How to read this note

- **Verification levels.** Every claim has an inline link. Where I could only read an abstract, a PubMed or repository record, or a search-index snippet (not the full text), the claim is marked **[abstract only]** or **[snippet only]**.
- **Blocked sources.** Several vendor pages (WHOOP "The Locker" articles, parts of the TrainingPeaks and Garmin help centers) returned HTTP 403 to automated fetching. Claims taken from them are marked **[snippet only]** and should be re-checked by hand before anyone relies on them.
- **Secondary sources** are flagged **[secondary]**.
- Evidence labels used in section 6: **Validated** means peer-reviewed evidence supports it. **Plausible** means it is extrapolated from evidence. **Speculative** means it is untested.

---

## TL;DR

1. **Session-RPE (sRPE = CR-10 rating × minutes)** is the only load metric with peer-reviewed validity or reliability evidence in *both* resistance training and combat sports. It needs no hardware. The combat-sport evidence comes from small samples ([Haddad 2017](https://doi.org/10.3389/fnins.2017.00612); [Uchida 2014](https://www.jssm.org/jssm-13-59.xml-abst)).
2. **Banister fitness-fatigue / ATL-CTL-TSB** is a sensible way to *visualise* load trends. As a predictor of individual performance, however, its parameters are unstable ([Hellard 2006](https://doi.org/10.1080/02640410500244697)). TrainingPeaks' default load inputs (TSS, hrTSS) are built for endurance sport. Its strength builder does **not** generate TSS **[snippet only]**.
3. **ACWR** is heavily contested. The criticisms are mathematical coupling, ratio artefacts, and no better injury prediction than chance-level models ([Lolli 2019](https://bjsm.bmj.com/content/53/15/921); [Impellizzeri 2020](https://doi.org/10.1123/ijspp.2019-0864); [Impellizzeri 2021](https://doi.org/10.1007/s40279-020-01378-6); [Wang 2020](https://doi.org/10.1007/s40279-020-01280-1)). Despite this, Garmin still exposes a load ratio with an "optimal" band.
4. **Interference effect.** For maximal strength and hypertrophy it is small or absent on average ([Schumann 2022](https://doi.org/10.1007/s40279-021-01587-7)). It is more visible for explosive strength, for lower-body strength in trained people, and for same-session or short-gap pairings ([Petré 2021](https://doi.org/10.1007/s40279-021-01426-9); [Robineau 2016](https://pubmed.ncbi.nlm.nih.gov/25546450/)). I found **no meta-analysis specific to boxing**.
5. **Products** (WHOOP, Garmin) mostly produce *readiness and strain scores*, not cross-discipline *plans*. Gym loggers (Hevy, Strong) track volume but are blind to boxing. Fitbod and RP Hypertrophy adjust *lifting* only.

---

## 1. Session-RPE (Foster et al.)

### Definition

- **Calculation.** About 30 min after a session, the athlete gives one global rating of the whole session on a modified CR-10 scale. Session load = RPE × duration (min), in arbitrary units (AU). The method comes from [Foster et al. 2001, *J Strength Cond Res* 15(1):109–115](https://pubmed.ncbi.nlm.nih.gov/11708692/) **[abstract only]**. Worked example: 87 min at RPE 4 = 348 AU ([Haddad et al. 2017](https://doi.org/10.3389/fnins.2017.00612)).
- **Original validation.** Foster 2001 compared sRPE against an HR-zone method in steady-state cycling, interval cycling, and basketball. It found a consistent relationship, although sRPE scores were systematically higher in absolute terms ([PubMed abstract](https://pubmed.ncbi.nlm.nih.gov/11708692/)) **[abstract only]**.

### Validation evidence

- **Broad review.** [Haddad et al. 2017 (Front Neurosci 11:612)](https://doi.org/10.3389/fnins.2017.00612) reviewed literature from 2001 to 2016. It found 36 studies of validity or reliability using the CR-10 sRPE. The authors concluded the method is valid and reliable across many sports and age groups.
- **Team sports, internal vs external load.** The [McLaren et al. 2018 meta-analysis (Sports Med 48:641–658)](https://shura.shu.ac.uk/26637) reported that sRPE-TL correlated with total distance (r ≈ 0.79). Training mode explained a large share of the between-study variance **[abstract only]**.
- **Resistance training.**
  - [Day, McGuigan, Brice & Foster 2004 (JSCR)](https://minds.wisc.edu/items/52717a14-95b3-41b4-b7dc-270d0cee0dd6) is a **reliability** study: ICC 0.88 across low, moderate, and high intensity, with n = 9 men **[abstract only]**.
  - Validity claims rest mainly on the companion McGuigan, Egan & Foster 2004 paper and later work such as [Sweet et al. / ECU record](https://ro.ecu.edu.au/ecuworks/1920). I could **not** retrieve the full text of either, so treat these as **[abstract/record only]**.
  - A later PubMed abstract ([pubmed 19255453](https://www.pubmed.gov/19255453/)) reported that sRPE taken 30 min after the session differed from the mean of per-set RPE for strength and hypertrophy protocols, but not for power protocols. I did not confirm its authors **[abstract only]**.
- **Boxing.**
  - [Uchida et al. 2014 (J Sports Sci Med 13:59–65)](https://www.jssm.org/jssm-13-59.xml-abst) studied 8 Olympic-level male boxers in easy, moderate, and hard sessions.
  - sRPE tracked intensity in parallel with HR-based TRIMP.
  - Timing (10 vs 30 min post-session) did not change the rating, so a rating taken at 10 min is acceptable.
  - The paper does **not** report a correlation coefficient with TRIMP ([PMC full text](https://pmc.ncbi.nlm.nih.gov/articles/PMC3918568)).
- **Other combat sports.**
  - Taekwondo and karate studies report correlations between sRPE and HR-based TRIMP. Samples are small (around 10 athletes) **[snippet only]**; I did not fetch these papers individually.
  - A BJJ systematic review (nine studies) used sRPE descriptively ([Retos](https://recyt.fecyt.es/index.php/retos/article/download/110657/82149/467587)) **[snippet only]**.
  - I found **no** sRPE validation study specific to MMA, and **no** large combat-sport validation.

### Limitations

- **One number for different kinds of stress.** sRPE collapses different stress types into a single AU. A 60-min heavy squat session and a 60-min sparring session can both score 420 AU while stressing different tissues and systems. This is inherent to any global internal-load measure. The internal vs external load framework ([Impellizzeri, Marcora & Coutts 2019, IJSPP 14(2):270–273](https://doi.org/10.1123/ijspp.2018-0935)) **[abstract only]** is the usual lens for this.
- **Varying correlation strength.** The relationship between internal and external load depends on mode and measure ([McLaren 2018](https://shura.shu.ac.uk/26637)).
- **Rest intervals.** Session-level metrics do not capture inter-set rest structure. Set RPE also tends to under-read near failure ([PMC10799610](https://www.ncbi.nlm.nih.gov/pmc/articles/PMC10799610/)) **[snippet only]**.
- **Modifiers.** Protocol details such as timing, phrasing, and familiarisation, as well as individual factors such as sex and menstrual phase, can shift ratings. A female-boxer study recommended objective measures during menstruation **[snippet only; source not individually verified]**. See [Haddad 2017](https://doi.org/10.3389/fnins.2017.00612) for the influencing factors.
- **Scale arithmetic.** CR-10 × minutes multiplies a category-ratio scale by time. AU totals are comparable *within* an athlete and protocol but not across them. This is my inference from the method; I did not find a primary source that states it in these words.

---

## 2. Banister impulse-response model and ATL/CTL/TSB

### The model

- **Origin.** Banister, Calvert, Savage & Bach, "A systems model of training for athletic performance", *Aust J Sports Med* 7:57–61 (1975). The model treats performance as fitness minus fatigue. Each is a first-order exponentially decaying response to daily training impulses. I could **not** retrieve the 1975 paper; its content is known through later reviews ([e.g. arXiv 2503.14841](https://arxiv.org/pdf/2503.14841)) **[secondary]**.
- **Time constants.** The 1976 IEEE follow-up reportedly fitted τ ≈ 50 d for fitness and τ ≈ 15 d for fatigue **[snippet only]**.
- **Known limitations.** [Hellard et al. 2006, *J Sports Sci* 24(5):509–520](https://doi.org/10.1080/02640410500244697) studied 9 elite swimmers. Model fit was reasonable (R² ≈ 0.79), but the parameters had wide confidence intervals and high collinearity, so individual parameter values are hard to interpret. The authors suggested considering alternative models **[abstract only]**.
- **Load input.** The model needs a single load number per day. Banister's original impulse was TRIMP (HR-weighted duration).

### The product version: TrainingPeaks Performance Management Chart (PMC)

- **Definitions.**
  - **CTL (Fitness):** exponentially weighted average of daily TSS over about 42 days.
  - **ATL (Fatigue):** the same, over about 7 days.
  - **TSB (Form):** yesterday's CTL minus yesterday's ATL.
  - Sources: [TrainingPeaks, "What is the PMC"](https://www.trainingpeaks.com/learn/articles/what-is-the-performance-management-chart/) and [TrainingPeaks glossary](https://www.trainingpeaks.com/learn/articles/glossary-of-trainingpeaks-metrics/).
  - The help-center Fitness (CTL) article calls 42 days the default ([help article 204071884](https://help.trainingpeaks.com/hc/en-us/articles/204071884-Fitness-CTL)) **[snippet only; 403]**. Starting CTL and ATL values can be adjusted ([226119807](https://help.trainingpeaks.com/hc/en-us/articles/226119807-Adjusting-CTL-ATL-Parameters)) **[snippet only]**.
  - Whether users can change the *decay constants* in TrainingPeaks is **unverified**. Coggan's material notes that the PMC is sensitive to the ATL constant **[secondary, forum quote]**.
- **Form guidance.** TrainingPeaks says there is "no single Form that works for every athlete" ([PMC article](https://www.trainingpeaks.com/learn/articles/what-is-the-performance-management-chart/)).
- **How load inputs are derived.**
  - **TSS (power-based):** TSS = hours × IF² × 100, where IF = NP/FTP. One hour at threshold = 100 TSS ([TrainingPeaks, NP/IF/TSS](https://www.trainingpeaks.com/learn/articles/normalized-power-intensity-factor-training-stress/)). TrainingPeaks itself notes TSS can understate load in HIIT ([TP blog](https://www.trainingpeaks.com/blog/understanding-the-limitations-of-tss-and-if-during-hiit-training/)).
  - **hrTSS:** based on time in HR zones relative to lactate-threshold HR. It is "conceptually modeled after" TRIMP and is described as less accurate than power or pace TSS. It is the fallback when other data are missing ([help article 204071944](https://help.trainingpeaks.com/hc/en-us/articles/204071944)) **[snippet only; 403]**.
  - **RPE-based estimate:** Joe Friel's table maps RPE to TSS per hour. For example, RPE 6 ≈ 70 TSS/h, so 30 min ≈ 35 TSS. Friel calls these estimates "far from perfect" ([TrainingPeaks, Estimating TSS](https://www.trainingpeaks.com/learn/articles/estimating-training-stress-score-tss/)). The table is endurance-oriented and not validated for lifting or boxing.
- **Strength training in TrainingPeaks.**
  - TrainingPeaks launched a Strength Workout Builder in July 2024 ([SGB press release](https://sgbonline.com/pressrelease/trainingpeaks-muscles-up-with-new-strength-feature/)) **[secondary]**.
  - Its help-center FAQ reportedly says the builder has **no planned-TSS field**, and that TSS comes only from uploaded device files ([Strength Builder FAQs](https://help.trainingpeaks.com/hc/en-us/articles/23361947242381-Strength-Workout-Builder-FAQs)) **[snippet only; 403]**.
  - Users have asked for strength TSS on TrainingPeaks' feedback forum ([UserVoice](https://peaksware.uservoice.com/forums/106657-trainingpeaks-customer-feedback/suggestions/48713474-new-strength-workout-builder-needs-tss)).
  - A TrainingPeaks blog post by a coach proposes a manual workaround: TSS ≈ RPE × 10, scaled by tonnage. It says such scores "don't need to be super precise" ([TP blog, Schultz](https://trainingpeaks.com/blog/cycling-strength-training-tss)). This is a coach's heuristic, not a validated method.

### Known limitations relevant to strength + boxing

- **One fatigue pool.** All stress goes into a single ATL. Local muscular or neuromuscular fatigue from heavy lower-body lifting is not separated from systemic or cardiovascular fatigue from boxing. This follows from the model's structure.
- **Endurance-normed inputs.** TSS and hrTSS anchor to a threshold. HR responds poorly to short, intermittent, high-intensity efforts such as lifting sets and boxing rounds. TrainingPeaks' own HIIT caveat above and Suunto's hrTSS note ([Suunto](https://www.suunto.com/en-ie/sports/News-Articles-container-page/training-with-tss-and-hrtss)) **[vendor, secondary]** both point this way.
- **Group-level parameters.** Default 42/7 constants are population defaults. Individually fitted parameters are unstable ([Hellard 2006](https://doi.org/10.1080/02640410500244697)).

---

## 3. ACWR (acute:chronic workload ratio)

### Origin

- **Hulin et al. 2014.** [Hulin, Gabbett, Blanch et al. 2014, *BJSM* 48(8):708–712](https://bjsm.bmj.com/content/48/8/708) followed 28 elite cricket fast bowlers over 43 bowler-seasons.
  - Acute load was 1 week; chronic load was a 4-week rolling average. Load was measured as balls bowled (external) and as sRPE (internal).
  - A ratio above 200% vs 50–99% was associated with injury: RR 3.3 (external) and RR 4.5 (internal).
  - The study is observational.
  - Sources: [Catapult-hosted PDF](https://unleash.catapult.com/wp-content/uploads/research//Cricket/Hulin%20(2014)%20Acute%20Workload%20Injury%20Risk%20Cricket.pdf) **[abstract only]**.
- **Gabbett 2016.** [Gabbett 2016, *BJSM* 50(5):273–280](https://pmc.ncbi.nlm.nih.gov/articles/PMC4789704) proposed the "sweet spot" of 0.8–1.3 and a "danger zone" at ≥1.5. He also cautioned that relationships differ by sport and that individual application "should be performed with caution".
- **IOC 2016 consensus.** The [IOC consensus (Soligard et al. 2016, *BJSM* 50(17):1030–1041)](https://pubmed.ncbi.nlm.nih.gov/27535989/) stated that poor load management is a major injury risk factor. A secondary account says it highlighted *relative* load (ACWR) and the 0.8–1.3 / >1.5 thresholds ([Pecci & McCall 2018](https://iris.univr.it/retrieve/f1422225-7ffc-489a-a4ee-2fedf94ae486/Fanchini_Despite%20association%2c%20the%20acute-chronic%20work%20load%20ratio%20does%20not%20predict%20non-contact%20injury%20in%20elite%20footballers_SMF_2018.pdf)) **[secondary; IOC wording not verified first-hand]**.

### Main criticisms

| Critique | Source | Gist |
|---|---|---|
| Mathematical coupling | [Lolli et al. 2019, BJSM 53(15):921–922](https://bjsm.bmj.com/content/53/15/921) **[abstract only]** | The acute week sits inside the chronic window. In simulation this created r ≈ 0.52 between acute and chronic load even with uncorrelated weekly data, and changed example ACWRs (1.45 coupled vs 1.71 uncoupled). |
| Rebuttal on coupling | [Coyne et al. 2019, IJSPP](https://ro.ecu.edu.au/ecuworkspost2013/7321/) **[abstract only]** | In one elite-sport dataset, coupled and uncoupled ratios were nearly perfectly correlated, so coupling had little practical effect. |
| Conceptual and causal pitfalls | [Impellizzeri et al. 2020, IJSPP 15(6):907–913](https://doi.org/10.1123/ijspp.2019-0864) **[abstract only]** | Recommending that coaches manipulate a ratio assumes a causal effect. Ratio data carry unrecognised assumptions. |
| Methodological pitfalls | [Impellizzeri et al. 2020, J Athl Train 55(9):893–901](https://pmc.ncbi.nlm.nih.gov/articles/PMC7534938) | No known physiological rationale for the ratio. Artefacts appear in simulation, so "ACWR predicts the upcoming TL" is more accurate than "ACWR predicts injuries". The paper notes that the Australian Institute of Sport advised against using ACWR as an injury-risk indicator. |
| Chronic term adds little | [Impellizzeri et al. 2021, Sports Med 51:581–592](https://doi.org/10.1007/s40279-020-01378-6) | Replacing chronic load with fixed or random values gave similar results. Neither ACWR nor acute load beat an intercept-only model meaningfully (c ≈ 0.57 / 0.54). The authors call for dismissing ACWR. |
| Analytic issues | [Wang, Trejo Vargas, Stokes, Steele & Shrier 2020, Sports Med 50:1243–1254](https://doi.org/10.1007/s40279-020-01280-1) **[abstract only]** | A ratio may be the wrong representation of change. EWMAs have an initial-value problem and are unsuitable for sports with tapers. The authors propose causal-inference approaches. *(Gabbett is not an author; the brief's "Wang et al." refers to this paper.)* |
| No better than a random denominator (Bayesian) | [Carbone et al. 2022, J Clin Med](https://www.ncbi.nlm.nih.gov/pmc/articles/PMC9572878/) **[abstract only]** | In elite soccer players, ACWR was no better than a synthetic ACWR built with a random denominator. |

### Current standing

ACWR is still used in practice. Garmin's load ratio is an example (section 5). In the methodological literature it is widely regarded as **not validated as an injury predictor**, and the evidence cited above points that way. I did **not** find a newer IOC statement formally retracting the 2016 endorsement, so the precise consensus status is **unverified**. Large week-to-week spikes relative to recent history remain a common-sense coaching heuristic. That is a different claim from "ratio X predicts injury".

---

## 4. Interference effect in concurrent training

### Meta-analytic evidence (mostly aerobic + strength, not boxing)

- **[Wilson et al. 2012, JSCR 26(8):2293–2307](https://doi.org/10.1519/JSC.0b013e31823a3e2d)** **[abstract only]**. Mean effect sizes for strength-only vs concurrent training:
  - strength 1.76 vs 1.44
  - hypertrophy 1.23 vs 0.85
  - power 0.91 vs 0.55, the only significant strength-vs-concurrent difference
  - Interference depended on the endurance modality, frequency, and duration. Running interfered more than cycling, per the paper's widely reported finding (I did not see this in the abstract text).
- **[Schumann et al. 2022, Sports Med 52:601–612](https://doi.org/10.1007/s40279-021-01587-7)** **[abstract only]**.
  - Concurrent training "does not compromise muscle hypertrophy and maximal strength development".
  - Explosive strength may be attenuated, "especially when aerobic and strength training are performed in the same session".
  - Aerobic type, frequency (fewer vs more than 5 sessions per week), training status, and age were not significant moderators.
- **[Petré et al. 2021, Sports Med 51:991–1010](https://doi.org/10.1007/s40279-021-01426-9)** ([PMC](https://pmc.ncbi.nlm.nih.gov/articles/PMC8053170)).
  - Concurrent training impaired lower-body 1RM in **trained** individuals (ES −0.35), but not in moderately trained or untrained individuals.
  - The impairment was more pronounced in the same session than in separate sessions.
- **[Huiberts, Wüst & van der Zwaard 2024, Sports Med 54:485–503](https://pmc.ncbi.nlm.nih.gov/articles/PMC10933151)** **[abstract only]** pooled 59 studies.
  - Lower-body strength was blunted in males (ES −0.43) but not females.
  - Training status moderated only VO₂max.
  - The authors call for more data on highly trained athletes.
- **Ordering within a session.**
  - [Murlasits et al. 2018, J Sports Sci 36(11):1212–1219](https://pubmed.ncbi.nlm.nih.gov/28783467/): doing strength before endurance gave about +3.96 kg in lower-body 1RM; aerobic capacity was unaffected **[abstract only]**.
  - [Eddens et al. 2018, Sports Med](https://pubmed.ncbi.nlm.nih.gov/28917030/) found a similar direction for lower-body dynamic strength **[abstract only]**.
- **Recovery spacing.** [Robineau et al. 2016, JSCR 30(3):672–683](https://pubmed.ncbi.nlm.nih.gov/25546450/) studied 58 amateur rugby players over 7 weeks.
  - With 0 h between modes, bench and half-squat strength gains were lower than with 6 h, 24 h, or strength only.
  - VO₂peak gains were highest with 24 h.
  - The authors concluded that 0 h, and to a lesser extent 6 h, is not optimal **[abstract only]**.

### Relevance to boxing

- **No direct evidence.** I found **no meta-analysis or RCT on interference specific to boxing or combat sports**. Boxing is not "aerobic training" in the sense these studies use. It is intermittent and high-intensity, includes upper-body impact and power work, and adds skill and neural load. Sparring also brings contact and head-impact load, which none of these load metrics capture.
- **Adjacent evidence.**
  - Combat sports are characterised as high-intensity, with different physiological profiles in strikers and grapplers ([Ruddock et al. 2021, Appl Sci 11:10658](https://mdpi.com/2076-3417/11/22/10658); [Sports Med 2016 systematic review](https://pubmed.ncbi.nlm.nih.gov/26993133/)) **[abstract only]**.
  - A 2022 systematic review of strength training in Olympic combat sports reported improvements in strength, power, and related qualities **[snippet only; source not individually verified]**.
- **What can be said.** Transferring concurrent-training findings to strength + boxing is **extrapolation**.
  - The most defensible transfers are the *direction* of the effects: protect lower-body and explosive strength by separating sessions, put strength first if they are combined, and allow ≥6 h, ideally about 24 h, between hard sessions of different modes.
  - The *magnitude* is small on average and individual.

---

## 5. Products

| Product | How it quantifies strength load | How it quantifies boxing or other sports | Output type | Planning across sports? |
|---|---|---|---|---|
| **TrainingPeaks** | Strength Builder (2024) plans sets, reps, RPE/RIR, but has **no planned TSS**. TSS comes only from device files ([FAQ](https://help.trainingpeaks.com/hc/en-us/articles/23361947242381-Strength-Workout-Builder-FAQs) **[snippet only]**). A manual RPE/tonnage TSS workaround exists ([blog](https://trainingpeaks.com/blog/cycling-strength-training-tss)). | hrTSS from HR, or manual RPE-estimated TSS ([Friel](https://www.trainingpeaks.com/learn/articles/estimating-training-stress-score-tss/)) | PMC (CTL/ATL/TSB), single load pool | A coach plans it. The platform is a calendar plus analytics and does not auto-adjust across sports (my reading of the docs). |
| **WHOOP** | Strain combines a cardiovascular load (HR) and a **muscular load**. With Strength Trainer logging it uses sets, reps, and weight plus accelerometer and gyroscope. Without logging it estimates from activity type and duration ([WHOOP muscular load](https://www.whoop.com/us/en/thelocker/how-whoop-measures-muscular-load/); [Strength Trainer R&D](https://www.whoop.com/us/en/thelocker/the-research-and-development-behind-strength-trainer/)) **[snippet only; 403]**. WHOOP reports a 97% repeat-workout correlation for muscular load; this is an internal, company-reported figure. | HR-based cardiovascular strain (boxing logged as an activity) | Strain 0–21 (log scale, Borg-inspired); Recovery 0–100% from HRV, RHR, respiratory rate, sleep, skin temperature, SpO₂ ([WHOOP developer docs](https://developer.whoop.com/docs/whoop-101/)) | Gives a daily **Strain Target** from Recovery and the user's intent ([Strain Coach](https://www.whoop.com/us/en/thelocker/strain-coach/) **[snippet only]**). This is a daily *dose* suggestion, not a cross-sport schedule or session-type plan. |
| **Garmin** | Training load = EPOC-based ([Garmin FAQ](https://support.garmin.com/en-US/?faq=SEkNpdGyhR917js0qQL3Q6) **[snippet only]**). EPOC is HR-derived, so strength sessions likely register low. The only source for that inference is [the5krunner](https://the5krunner.com/garmin-features/training/acute-load/) **[secondary]**. I found no official Garmin statement on strength load. | Same EPOC load for any HR-recorded activity | **Acute Load** = "weighted sum of … EPOC for the last several days". **Load ratio** bands: 0.8–1.4 optimal, 1.5–1.9 high, ≥2.0 very high ([Enduro 4 manual](https://www8.garmin.com/manuals/webhelp/GUID-25EFCCBC-D0EB-4E1B-AE9F-B4B900891C20/EN-US/GUID-AEDB0872-C5A1-4378-86D5-2239734B59E8.html)). **Training Readiness** 1–100 from sleep, recovery time, HRV status, acute load, sleep and stress history ([Instinct 2 manual](https://www8.garmin.com/manuals/webhelp/GUID-31D23DBB-57C2-4DF7-A0C9-8D1A00AB4BE7/EN-US/GUID-C21BE0C8-A08E-4DA1-B6C6-2E0E2DDDB372.html)). | Readiness messages ("Time to slow down"). **Daily Suggested Workouts** cover **running and cycling only** ([Garmin FAQ](https://support.garmin.com/en-US/?faq=oYknGZ910l1pfBNzkDHX6A) **[snippet only]**). Nothing for lifting or boxing. Note that Garmin productises an ACWR-style ratio despite the critique in section 3. |
| **Hevy** | Logs sets, reps, weight. Shows sets per muscle group per week and volume load (sets × reps × weight) ([Hevy help: Statistics](https://help.hevyapp.com/hc/en-us/articles/35702030346903-Hevy-Statistics-Explained-Track-Your-Training-Progress-and-Muscle-Growth)) **[snippet only]**. | None. Other sports are not modelled as load. | Descriptive stats | No |
| **Strong** | Logs sets, reps, weight, optional RPE. Volume and 1RM progression graphs ([App Store](https://apps.apple.com/gb/app/id464254577)) **[store listing]**. | None | Descriptive stats | No |
| **Fitbod** | Per-muscle "recovery %" (0–100) from logged sets, reps, load. Full recovery takes up to about 7 days ([Fitbod help: Muscle Recovery](https://help.fitbod.me/hc/en-us/articles/360006269014-Muscle-Recovery)) **[snippet only]**. The formula is not published. | External activity from Apple Health, Strava, etc. can adjust recovery (same source) | Generates the next lifting workout | Adjusts lifting around other activity. It does not plan the other sport. |
| **RP Hypertrophy** | Weekly volume and load progression adjusted from user ratings of pump, soreness, and workload ([App Store](https://apps.apple.com/us/app/rp-hypertrophy/id1555614554)) **[store listing; algorithm not published]** | None | Mesocycle plan for hypertrophy | Lifting only |

**Pattern.** Wearables (WHOOP, Garmin) give **readiness or dose** signals that are agnostic to sport and mostly HR-derived. WHOOP adds a proprietary muscular-load channel. Lifting apps give **volume detail** but ignore boxing. Fitbod and RP **auto-adjust lifting** from feedback or recovery heuristics. None of the products I checked documents a feature that plans **across** two disciplines: priorities, which session goes on which day, and which sport gives way when the athlete is fatigued.

---

## 6. Gaps a multi-discipline planning engine could address

### Validated (peer-reviewed support exists)

- **One cheap common-currency metric.** sRPE works for both lifting and boxing ([Haddad 2017](https://doi.org/10.3389/fnins.2017.00612); [Uchida 2014](https://www.jssm.org/jssm-13-59.xml-abst); [Day 2004](https://minds.wisc.edu/items/52717a14-95b3-41b4-b7dc-270d0cee0dd6)). It needs no wearable.
- **Separating hard sessions of different modes.** Same-session or 0-h pairing impairs strength gains more than ≥6–24 h spacing ([Robineau 2016](https://pubmed.ncbi.nlm.nih.gov/25546450/); [Petré 2021](https://doi.org/10.1007/s40279-021-01426-9); [Schumann 2022](https://doi.org/10.1007/s40279-021-01587-7)).
- **Strength first if sessions are combined**, when lower-body strength is a priority ([Murlasits 2018](https://pubmed.ncbi.nlm.nih.gov/28783467/)).
- **Separating volume tracking from load tracking.** External measures (sets per muscle, tonnage, rounds) and internal measures (sRPE) answer different questions, and their relationship depends on the mode ([McLaren 2018](https://shura.shu.ac.uk/26637); [Impellizzeri 2019](https://doi.org/10.1123/ijspp.2018-0935)).

### Plausible but not validated for this population

- **Separate fatigue channels.** Track at least three: systemic or cardio fatigue, local lower-body fatigue, and upper-body or impact fatigue. A heavy squat day would then limit lower-body-intensive boxing conditioning without blocking technical pad work. This is motivated by the interference literature showing lower-body and explosive outcomes are most affected. **No validated multi-channel model exists for strength + boxing.**
- **Priority weighting.** For example: "boxing is primary in fight camp, strength is maintenance". The engine would then decide which sport's volume is cut first when readiness is low. This is standard periodisation logic, but I found no RCT on priority-based auto-adjustment.
- **EWMA-smoothed sRPE trend for display only.** Show the trend without ratio thresholds, as an ATL/CTL-style visual.

### Speculative (untested; do not present as evidence-based)

- Predicting injury risk or "optimal" weekly load from any of these metrics.
- Individually fitted Banister parameters for an athlete with two very different load types. Parameter instability is documented even in single-sport swimmers ([Hellard 2006](https://doi.org/10.1080/02640410500244697)).
- Readiness-driven daily swapping of session *types* (e.g., swapping sparring for technique on a low-HRV day) as a way to improve outcomes. It is intuitive but not evaluated in combat sports to my knowledge.
- Quantifying head-impact or sparring load. No validated load metric was found in this search.

---

## Implications for Athlete Engine

### Open questions for the discovery interview

0. **Target athlete.** Who is the first user segment? It could be "anyone combining disciplines", a specific family such as strength + a skill/combat sport, or strength + endurance. It could also be only the founder at first. The evidence and the right fatigue channels differ by combination: strength + running interferes differently than strength + boxing.
1. **Goal hierarchy.** What is the athlete's primary goal: performance in one discipline (with a competition date?), strength (which lifts?), or body composition? Does this change by phase (e.g. pre-competition vs off-season)? *Example: boxing fight camp vs off-season.*
2. **Session anatomy.** What does a session of each discipline actually contain, and which session types are high-cost or protected? *Example: boxing splits into technique, pads, bag, conditioning and sparring, with sparring as a protected category.*
3. **Current scheduling.** Do disciplines ever share a day? Which comes first, and with what gap? Which sessions are fixed by someone else, such as a coach, a club timetable or a team schedule, so the engine cannot move them?
4. **Inputs the user will actually provide.** Is a post-session RPE (one number) acceptable? Is a full set/rep log acceptable? Does the user wear WHOOP, Garmin, or nothing?
5. **Adjustment levers.** What may the engine change: volume (sets), intensity, day order, session swaps, or skipping? What is off-limits (e.g., fixed class or team-training times)?
6. **Trust and explanation.** Does the user want a recommendation with a rationale, or just a plan? How should the engine handle disagreement with a coach?
7. **Success metric.** How will we know a recommendation was good (progression in the priority discipline, perceived freshness for key sessions, adherence)?

### Candidate load metric for an MVP

- **Primary metric.** Use **session-RPE (CR-10 × minutes), logged per session and tagged by discipline and session type**. Example tags for the founder's case are `strength:lower`, `strength:upper`, `boxing:technical` and `boxing:sparring`; another athlete would use `running:intervals` or `cycling:endurance`. sRPE is sport-agnostic and has validity or reliability evidence across many sports, including resistance training and combat sports ([Haddad 2017](https://doi.org/10.3389/fnins.2017.00612)). It needs no hardware.
- **Optional strength detail.** Add **sets per muscle group** for lifting, which Hevy- or Strong-style imports could provide.
- **Trend display.** Show trends as rolling or EWMA sums per tag. **No ACWR thresholds.**

### What NOT to claim

- Do not claim the engine predicts or reduces **injury risk**. ACWR-style claims are contested ([Impellizzeri 2021](https://doi.org/10.1007/s40279-020-01378-6)), and nothing here was validated for boxing.
- Do not present any "optimal ratio" or "sweet spot" band as evidence-based.
- Do not present a single "readiness" or "form" number as a validated measure of preparedness for boxing or lifting.
- Do not claim validated interference magnitudes for strength + boxing. Say instead that recommendations follow concurrent-training evidence from other modalities.
- Do not equate AU across disciplines as if 400 AU of sparring equals 400 AU of squats physiologically.
- Do not cite vendor-internal figures (e.g., WHOOP's 97%) as independent validation.

---

## Sources I could not fully verify

- **Banister et al. 1975** (Aust J Sports Med): the original paper was not retrieved.
- **McGuigan, Egan & Foster 2004; Sweet et al. 2004:** I saw only abstracts or repository records.
- **IOC 2016 consensus:** the exact ACWR wording was not read first-hand.
- **Status of an updated IOC position on ACWR:** unknown.
- **Vendor pages returning 403** (WHOOP Locker; TrainingPeaks help center articles 204071884, 204071944, 226119807, 23361947242381; Garmin support FAQs): I relied on search-index snippets. Re-check manually.
- **Taekwondo, karate, and female-boxer sRPE studies:** mentioned in search snippets only. Individual citations need confirmation before use.

---

## Addendum: cross-check against a second report (ChatGPT, 2026-12-08)

The user supplied a second research report, *"Gestión de cargas en el atleta multideporte"*, generated by ChatGPT (Spanish, 21 pp.). It is **not** a primary source. Its additions are listed below with the verification status of each.

### Additions worth keeping

- **Differential RPE (dRPE).** Instead of one global rating, the athlete rates several dimensions separately, for example breathlessness (sRPE-B) and leg-muscle exertion (sRPE-L); the report also proposes upper-body and technical-cognitive. The source is [McLaren et al. 2017, *J Sci Med Sport* 20:290–295](https://doi.org/10.1016/j.jsams.2016.06.011), a study of 29 professional rugby union players ([repository record](https://eprints.ncl.ac.uk/266560); [post-print](https://irep.ntu.ac.uk/id/eprint/37211)). The repository record reports that dRPE loads explained 66–91% of the variance in sRPE-TL **[record only]**.
  - **Relevance.** dRPE directly addresses this note's main sRPE limitation: a squat day and a sparring day collapse into the same AU.
  - **Caveat.** It was validated for breathlessness and legs in team sport. "Upper body" and "technical-cognitive" are the report's extrapolations and are **not validated**, especially not for boxing.
- **Monotony and strain.** Monotony = mean daily load / SD of daily load over 7 days. Strain = weekly load × monotony. Both are attributed to Foster. The report frames them as pattern descriptors, not danger thresholds. The formula is not verified here against Foster 1998.
- **Polar Training Load Pro.** This product was missing from section 5 above. It keeps **Cardio Load** (TRIMP), **Muscle Load** (kJ from power, running and cycling only) and **Perceived Load** (RPE × duration) separate, and it computes Strain (7 d) / Tolerance (28 d) on cardio load ([Polar support](https://support.polar.com/en/training-load-pro); [white paper](https://www.polar.com/sites/default/files/static/science/white-papers/polar-training-load-pro-white-paper.pdf)) **[snippet only]**. It is the closest existing product to "separate load channels". However, its muscle load does not cover lifting or boxing.
- **Monitoring layers.** The report separates five layers: external load, internal load, wellbeing, readiness and outcome. This follows [Gabbett et al. 2017](https://doi.org/10.1136/bjsports-2016-097298) and [Bourdon et al. 2017](https://doi.org/10.1123/ijspp.2017-0208). It is a useful vocabulary for the glossary; not verified first-hand here.
- **Subjective measures.** [Saw et al. 2016](https://doi.org/10.1136/bjsports-2015-094758) reports that subjective self-report measures tracked acute training changes better than common objective ones. This supports an RPE-first, no-wearable MVP **[not verified here]**.
- **Proximity to failure.** [Weakley 2022](https://doi.org/10.1007/s40279-022-01667-2) and [Refalo 2024](https://pubmed.ncbi.nlm.nih.gov/38970765/) are cited for RIR. RIR is a candidate strength-set input **[not verified here]**.

### Content that is a hypothesis, not evidence

The report labels some of these as hypotheses itself, but they read like specifications. Treat them as hypotheses:

- **Interference heatmap.** The "Mapa operativo de interferencia" grid (Muy alta / Alta / Media / Baja per strength × modality) is **not taken from any cited study**. None of the cited meta-analyses involve boxing.
- **Overlap formula.** `Overlap = segment × modality × intensity × temporal proximity × priority` is an invented heuristic.
- **EWMA windows.** The per-dimension windows (e.g. 2–5 d / 14–28 d for lower body) are unsupported starting guesses.
- **Robust-z fusion.** The robust-z fusion across metrics is a reasonable statistical technique, but it has no validation in this domain.

### Scope warning

The report already sets out:
- a full architecture: event sourcing, a 10-entity data model, an 8-step feature pipeline and a 6-dimension state vector;
- a validation plan for a 30–60 athlete cohort.

These are **design decisions made before discovery**, and they are sized well beyond a solo, roughly 5 h/week MVP. Use them as a menu of options to grill, not as a plan.
